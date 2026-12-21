package com.example.ui.screens.auth

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.config.RitaConfig
import com.example.core.phone.PhoneNormalizer
import com.example.ui.components.CountryCodePickerSheet
import com.example.ui.components.CountryCodeSelectorField
import com.example.ui.components.LtrText
import com.example.ui.components.RitaLogoMark
import com.example.ui.components.RitaPrimaryButton
import com.example.ui.components.RitaStatusBanner
import com.example.ui.components.RitaTopBar
import com.example.ui.theme.AdminContainer
import com.example.ui.theme.AdminOnContainer
import com.example.ui.theme.AdminPrimary
import com.example.ui.theme.RitaOnlineGreen
import com.example.ui.theme.RitaTealDark
import com.example.ui.theme.RitaTealPrimary
import com.example.ui.viewmodel.AuthUiState
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onResolveSession: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 550),
        label = "splash_alpha"
    )

    LaunchedEffect(Unit) {
        visible = true
        delay(900)
        onResolveSession()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(RitaTealPrimary, RitaTealDark))
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.alpha(alpha)
        ) {
            RitaLogoMark(size = 96.dp)
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "ریتا",
                style = MaterialTheme.typography.displayLarge,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            LtrText(
                text = "RITA",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "ارتباط امن، خصوصی و شفاف",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
fun WelcomeScreen(
    state: AuthUiState,
    onNavigateRegister: () -> Unit,
    onNavigateLogin: () -> Unit,
    onNavigateAdminLogin: () -> Unit,
    onRetryHealth: () -> Unit
) {
    Scaffold(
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
            // Hero visual banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(28.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_welcome_hero_1797791672747),
                    contentDescription = "تصویر خوش‌آمدگویی پیام‌رسان ریتا",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f))
                            )
                        )
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp)
                ) {
                    RitaLogoMark(size = 48.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "ریتا (RITA)",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "پیام‌رسان خصوصی و تماس صوتی",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Backend connection status badge (transparent & real)
            if (state.backendReachable != null) {
                val ok = state.backendReachable == true
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (ok) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .clickable(enabled = !ok) { onRetryHealth() }
                        .testTag("backend_status_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = if (ok) RitaOnlineGreen else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (ok) "متصل به سرور Arianet BaaS" else "بررسی مجدد اتصال سرور",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (ok) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.error
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            Text(
                text = "به پیام‌رسان خصوصی ریتا خوش آمدید",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "گفتگوهای خصوصی، تماس صوتی واقعی و کشف مخاطبین فقط از میان شماره‌های ذخیره‌شده خودتان.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(28.dp))

            // Feature highlight pills
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FeatureRow("احراز هویت واقعی با شماره تلفن و پیامک OTP")
                    FeatureRow("نمایش فقط مخاطبین ذخیره‌شده در دفترچه تلفن شما")
                    FeatureRow("حریم خصوصی کامل؛ هیچ کاربری عمومی نمایش داده نمی‌شود")
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            RitaPrimaryButton(
                text = "ثبت‌نام با شماره تلفن",
                onClick = onNavigateRegister,
                modifier = Modifier.testTag("welcome_register_button")
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onNavigateLogin,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("welcome_login_button")
            ) {
                Text(text = "ورود به حساب کاربری", style = MaterialTheme.typography.labelLarge)
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(24.dp))

            // Footer with creator credit & discreet admin gateway icon (not cluttered for normal users)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "ساخته‌شده توسط ${RitaConfig.CREATOR_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = onNavigateAdminLogin,
                    modifier = Modifier.testTag("discreet_admin_entry")
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "ورود مدیریت",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun PhoneAuthScreen(
    isRegistration: Boolean,
    state: AuthUiState,
    onSelectCountry: (com.example.core.phone.CountryCode) -> Unit,
    onPhoneChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    var showCountrySheet by remember { mutableStateOf(false) }
    val isAdminIdentifier = PhoneNormalizer.isAdminPhone(state.phoneInput, state.knownAdminPhone)

    if (showCountrySheet) {
        CountryCodePickerSheet(
            onSelect = onSelectCountry,
            onDismiss = { showCountrySheet = false }
        )
    }

    Scaffold(
        topBar = {
            if (onBack != null) {
                RitaTopBar(
                    title = if (isRegistration) "ثبت‌نام کاربر جدید" else "ورود به حساب",
                    onBack = onBack
                )
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp)
        ) {
            if (onBack == null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RitaLogoMark(size = 72.dp)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "ریتا",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(28.dp))
            }

            Text(
                text = "ثبت‌نام کاربر جدید",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = if (onBack == null) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "شماره تلفن همراه خود را وارد کنید تا کد تأیید پیامکی برای شما ارسال شود.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = if (onBack == null) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(28.dp))

            Text(text = "کشور", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            CountryCodeSelectorField(
                selectedCountry = state.selectedCountry,
                onClick = { showCountrySheet = true }
            )

            Spacer(modifier = Modifier.height(18.dp))

            Text(text = "شماره تلفن همراه", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = state.phoneInput,
                    onValueChange = onPhoneChange,
                    placeholder = { Text(state.phoneExample) },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    prefix = {
                        Text(
                            text = "${state.selectedCountry.flagEmoji} ${state.selectedCountry.dialCode} ",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    supportingText = {
                        val defaultHint = if (isAdminIdentifier) {
                            "برای ادامه دکمه زیر را لمس کنید."
                        } else {
                            "مثال ${state.selectedCountry.nameFa}: ${state.selectedCountry.dialCode} ${state.phoneExample}"
                        }
                        Text(
                            text = state.phoneValidationError ?: defaultHint,
                            color = if (state.phoneValidationError != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    },
                    isError = state.phoneValidationError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("phone_number_input")
                )
            }

            if (state.errorMessage != null) {
                Spacer(modifier = Modifier.height(14.dp))
                RitaStatusBanner(message = state.errorMessage, isError = true)
            }

            Spacer(modifier = Modifier.height(24.dp))

            RitaPrimaryButton(
                text = if (isAdminIdentifier) "ادامه" else "دریافت کد تأیید پیامکی",
                isLoading = state.isLoading,
                enabled = state.phoneInput.isNotBlank(),
                onClick = onSubmit,
                modifier = Modifier.testTag("send_otp_button")
            )
        }
    }
}

@Composable
fun OtpVerificationScreen(
    state: AuthUiState,
    onOtpChange: (String) -> Unit,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = { RitaTopBar(title = "تأیید پیامکی", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text(
                text = "کد ۶ رقمی را وارد کنید",
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.pendingCountry.flagEmoji,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = state.pendingCountry.nameFa,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "کد تأیید به این شماره ارسال شد",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    LtrText(
                        text = state.pendingPhoneE164,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = state.otpCodeInput,
                    onValueChange = onOtpChange,
                    placeholder = { Text("123456") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("otp_code_input")
                )
            }

            if (state.infoMessage != null) {
                Spacer(modifier = Modifier.height(14.dp))
                RitaStatusBanner(message = state.infoMessage, isError = false)
            }
            if (state.errorMessage != null) {
                Spacer(modifier = Modifier.height(14.dp))
                RitaStatusBanner(message = state.errorMessage, isError = true)
            }

            Spacer(modifier = Modifier.height(24.dp))

            RitaPrimaryButton(
                text = "تأیید و ورود",
                enabled = state.otpCodeInput.length == 6,
                isLoading = state.isLoading,
                onClick = onVerify,
                modifier = Modifier.testTag("verify_otp_button")
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.otpSecondsRemaining > 0) {
                    Text(
                        text = "ارسال مجدد تا ${PhoneNormalizer.toPersianDigits(state.otpSecondsRemaining.toString())} ثانیه دیگر",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    TextButton(
                        onClick = onResend,
                        modifier = Modifier.testTag("resend_otp_button")
                    ) {
                        Text(text = "ارسال مجدد کد تأیید", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminPasswordSetupScreen(
    state: AuthUiState,
    onCreatePassword: (newPassword: String, confirmPassword: String) -> Unit,
    onBack: () -> Unit
) {
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showNewPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }

    val minLengthOk = newPassword.length >= 10
    val matches = confirmPassword.isNotEmpty() && newPassword == confirmPassword

    Scaffold(
        topBar = {
            RitaTopBar(
                title = "ایجاد رمز عبور مدیر",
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = AdminContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        tint = AdminPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "راه‌اندازی اولیه حساب مدیر اصلی",
                            style = MaterialTheme.typography.titleSmall,
                            color = AdminOnContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "این صفحه فقط برای اولین بار نمایش داده می‌شود. رمز عبور شما به صورت هش‌شده روی سرور Arianet ذخیره شده و پس از ثبت، این مرحله برای همیشه قفل می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminOnContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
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
                    Text(
                        text = "شماره ثابت مدیر اصلی",
                        style = MaterialTheme.typography.labelLarge
                    )
                    LtrText(
                        text = state.knownAdminPhone,
                        style = MaterialTheme.typography.titleMedium,
                        color = AdminPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(text = "ایجاد رمز عبور جدید", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = newPassword,
                onValueChange = { newPassword = it },
                placeholder = { Text("حداقل ۱۰ کاراکتر") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showNewPassword = !showNewPassword }) {
                        Icon(
                            imageVector = if (showNewPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "نمایش رمز"
                        )
                    }
                },
                supportingText = {
                    Text(
                        text = if (newPassword.isNotEmpty() && !minLengthOk) {
                            "رمز عبور باید حداقل ۱۰ کاراکتر باشد."
                        } else {
                            "هیچ رمز پیش‌فرضی وجود ندارد؛ رمز امن خود را انتخاب کنید."
                        },
                        color = if (newPassword.isNotEmpty() && !minLengthOk) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                },
                isError = newPassword.isNotEmpty() && !minLengthOk,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_setup_new_password")
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(text = "تکرار رمز عبور جدید", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                placeholder = { Text("دوباره همان رمز را وارد کنید") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                        Icon(
                            imageVector = if (showConfirmPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "نمایش رمز"
                        )
                    }
                },
                supportingText = {
                    if (confirmPassword.isNotEmpty() && !matches) {
                        Text(
                            text = "تکرار رمز عبور با رمز جدید یکسان نیست.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                isError = confirmPassword.isNotEmpty() && !matches,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_setup_confirm_password")
            )

            if (state.errorMessage != null) {
                Spacer(modifier = Modifier.height(16.dp))
                RitaStatusBanner(message = state.errorMessage, isError = true)
            }

            Spacer(modifier = Modifier.height(24.dp))

            RitaPrimaryButton(
                text = "ایجاد رمز عبور",
                containerColor = AdminPrimary,
                isLoading = state.isLoading,
                enabled = minLengthOk && matches,
                onClick = { onCreatePassword(newPassword, confirmPassword) },
                modifier = Modifier.testTag("admin_setup_submit_button")
            )
        }
    }
}

@Composable
fun AdminLoginScreen(
    state: AuthUiState,
    prefilledPhone: String = "",
    onLogin: (String, String) -> Unit,
    onBack: () -> Unit
) {
    var phone by remember(prefilledPhone) { mutableStateOf(prefilledPhone) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            RitaTopBar(
                title = "ورود اختصاصی مدیر",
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = AdminContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        tint = AdminPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "این بخش فقط برای مدیر اصلی ریتا است. احراز هویت مدیر بدون پیامک OTP و فقط با بررسی رمز عبور هش‌شده در سرور انجام می‌شود.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AdminOnContainer
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (prefilledPhone.isNotBlank()) {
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
                        Text(
                            text = "حساب مدیر اصلی",
                            style = MaterialTheme.typography.labelLarge
                        )
                        LtrText(
                            text = prefilledPhone,
                            style = MaterialTheme.typography.titleMedium,
                            color = AdminPrimary
                        )
                    }
                }
            } else {
                Text(text = "شماره مدیر اصلی", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = PhoneNormalizer.toLatinDigits(it) },
                        placeholder = { Text(RitaConfig.MAIN_ADMIN_PHONE_DISPLAY) },
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_phone_input")
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(text = "رمز عبور مدیر", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                placeholder = { Text("رمز عبور ثبت‌شده مدیر") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "نمایش رمز"
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_password_input")
            )

            if (state.errorMessage != null) {
                Spacer(modifier = Modifier.height(16.dp))
                RitaStatusBanner(message = state.errorMessage, isError = true)
            }

            Spacer(modifier = Modifier.height(24.dp))

            RitaPrimaryButton(
                text = "ورود به پنل مدیریت",
                containerColor = AdminPrimary,
                isLoading = state.isLoading,
                enabled = phone.isNotBlank() && password.isNotBlank(),
                onClick = { onLogin(phone, password) },
                modifier = Modifier.testTag("admin_login_submit_button")
            )
        }
    }
}
