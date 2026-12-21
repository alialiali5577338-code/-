package com.example.ui.screens.auth

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.validation.UsernameValidator
import com.example.ui.components.LtrText
import com.example.ui.components.RitaLogoMark
import com.example.ui.components.RitaPrimaryButton
import com.example.ui.components.RitaStatusBanner
import com.example.ui.theme.RitaOnlineGreen

@Composable
fun UsernameSetupScreen(
    phoneE164: String,
    isLoading: Boolean,
    errorMessage: String?,
    onSaveUsername: (String) -> Unit,
    onClearError: () -> Unit
) {
    var rawUsername by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val normalizedPreview = remember(rawUsername) { UsernameValidator.normalize(rawUsername) }

    Scaffold(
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
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                RitaLogoMark(size = 64.dp)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "انتخاب نام کاربری",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "شماره تلفن شما با موفقیت تأیید شد. اکنون یک نام کاربری یکتا برای حساب ریتای خود انتخاب کنید.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            if (phoneE164.isNotBlank()) {
                Spacer(modifier = Modifier.height(20.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = RitaOnlineGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "شماره تأییدشده",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        LtrText(
                            text = phoneE164,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(text = "نام کاربری", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))

            val isPersianInput = UsernameValidator.containsPersian(rawUsername)
            OutlinedTextField(
                value = rawUsername,
                onValueChange = { value ->
                    rawUsername = value.take(25)
                    localError = null
                    onClearError()
                },
                placeholder = { Text("مثلاً علی_اکبری یا ali_akbari") },
                leadingIcon = { Icon(Icons.Default.AlternateEmail, contentDescription = null) },
                supportingText = {
                    val hint = localError ?: "۳ تا ۲۴ کاراکتر؛ حروف فارسی یا انگلیسی، عدد و خط زیر (_)"
                    Text(
                        text = hint,
                        color = if (localError != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                },
                isError = localError != null,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    textDirection = androidx.compose.ui.text.style.TextDirection.Content
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("username_setup_input")
            )

            if (normalizedPreview.isNotBlank() && localError == null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "نام کاربری نهایی: ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isPersianInput) {
                        Text(
                            text = normalizedPreview,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        LtrText(
                            text = "@$normalizedPreview",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(14.dp))
                RitaStatusBanner(message = errorMessage, isError = true)
            }

            Spacer(modifier = Modifier.height(24.dp))

            RitaPrimaryButton(
                text = "ثبت نام کاربری و ادامه",
                isLoading = isLoading,
                enabled = rawUsername.isNotBlank(),
                onClick = {
                    val result = UsernameValidator.validate(rawUsername)
                    if (!result.isValid) {
                        localError = result.errorMessageFa
                    } else {
                        localError = null
                        onSaveUsername(result.normalized)
                    }
                },
                modifier = Modifier.testTag("username_setup_submit_button")
            )
        }
    }
}
