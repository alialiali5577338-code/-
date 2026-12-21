package com.example.data.auth

import com.example.core.network.ApiResult
import com.example.core.network.ArianetHttpClient
import com.example.core.security.EncryptedSessionStore
import com.example.core.security.StoredSession
import com.example.data.model.UserProfile
import org.json.JSONObject

data class OtpDispatchInfo(
    val messageFa: String,
    val expiresInSeconds: Int,
    val resendAfterSeconds: Int
)

/**
 * Real authentication repository connected directly to Arianet BaaS native Auth endpoints:
 * - POST /auth/v1/otp (sms_provider: "arianet" verified live on project anheubxyoe0y14u5je9j)
 * - POST /auth/v1/verify (type: "sms")
 * - POST /auth/v1/token?grant_type=refresh_token
 * - GET  /auth/v1/user
 *
 * Note: The project's Edge Function /functions/v1/phone_otp_auth currently returns a placeholder
 * Hello World response, so the app uses Arianet's live native SMS OTP endpoints directly.
 * Never generates, logs, or accepts fake/hardcoded OTP codes.
 */
class AuthRepository(
    private val http: ArianetHttpClient,
    private val sessionStore: EncryptedSessionStore
) {
    fun getRestoredSession(): StoredSession? = sessionStore.getSession()

    suspend fun requestPhoneOtp(phoneE164: String, purpose: String): ApiResult<OtpDispatchInfo> {
        if (com.example.core.phone.PhoneNormalizer.isAdminPhone(phoneE164, sessionStore.getKnownAdminPhone())) {
            return ApiResult.Error(
                messageFa = "این شماره به حساب مدیریت اختصاص دارد و ورود با پیامک OTP مجاز نیست.",
                code = 403,
                errorCode = "admin_phone_reserved"
            )
        }
        val otpPayload = JSONObject()
            .put("phone", phoneE164)
            .put("create_user", true)

        return when (val res = http.postJson("/auth/v1/otp", otpPayload, useUserToken = false)) {
            is ApiResult.Success -> ApiResult.Success(
                OtpDispatchInfo(
                    messageFa = "کد تأیید از طریق پیامک به شماره شما ارسال شد.",
                    expiresInSeconds = 180,
                    resendAfterSeconds = 60
                )
            )
            is ApiResult.Error -> {
                val friendly = when {
                    res.code == 429 || res.errorCode == "over_sms_send_rate_limit" ->
                        "تعداد درخواست پیامک بیش از حد مجاز است. لطفاً کمی بعد دوباره تلاش کنید."
                    res.errorCode == "sms_send_failed" || res.code == 502 || res.code == 503 ->
                        "ارسال پیامک از طریق سرور Arianet ناموفق بود. لطفاً تنظیمات سرویس‌دهنده پیامک را بررسی کنید."
                    res.errorCode == "phone_provider_disabled" ->
                        "ورود با شماره تلفن در تنظیمات Arianet غیرفعال است."
                    else -> res.messageFa
                }
                ApiResult.Error(
                    messageFa = friendly,
                    code = res.code,
                    isNotConfigured = res.isNotConfigured,
                    errorCode = res.errorCode
                )
            }
        }
    }

    suspend fun verifyPhoneOtp(
        phoneE164: String,
        code: String
    ): ApiResult<StoredSession> {
        val cleanCode = code.trim()
        if (!Regex("^\\d{6}$").matches(cleanCode)) {
            return ApiResult.Error("کد تأیید باید ۶ رقم عددی باشد.")
        }

        val verifyBody = JSONObject()
            .put("phone", phoneE164)
            .put("token", cleanCode)
            .put("type", "sms")

        return when (val res = http.postJson("/auth/v1/verify", verifyBody, useUserToken = false)) {
            is ApiResult.Success -> parseAndPersistSession(res.data, phoneE164)
            is ApiResult.Error -> {
                val friendly = when {
                    res.errorCode == "otp_expired" ->
                        "کد تأیید منقضی شده یا نامعتبر است. لطفاً کد جدید دریافت کنید."
                    res.errorCode == "invalid_credentials" || res.code == 401 ->
                        "کد تأیید واردشده نادرست است."
                    res.code == 429 ->
                        "تعداد تلاش‌های اشتباه بیش از حد مجاز است. لطفاً کمی بعد دوباره تلاش کنید."
                    else -> res.messageFa
                }
                ApiResult.Error(
                    messageFa = friendly,
                    code = res.code,
                    isNotConfigured = res.isNotConfigured,
                    errorCode = res.errorCode
                )
            }
        }
    }

    private suspend fun parseAndPersistSession(
        rawJson: String,
        fallbackPhoneE164: String
    ): ApiResult<StoredSession> {
        val obj = http.parseJsonObjectOrEmpty(rawJson)
        val token = obj.optString("access_token")
        val refreshToken = obj.optString("refresh_token")
        val userObj = obj.optJSONObject("user")
        val userId = userObj?.optString("id").orEmpty()
        if (token.isBlank() || userId.isBlank()) {
            return ApiResult.Error("پاسخ احراز هویت سرور ناقص بود. لطفاً دوباره تلاش کنید.")
        }

        val serverPhone = userObj?.optString("phone").orEmpty()
            .let { if (it.isNotBlank() && !it.startsWith("+")) "+$it" else it }
            .ifBlank { fallbackPhoneE164 }

        val meta = userObj?.optJSONObject("user_metadata")
        var displayName = meta?.optString("display_name")?.takeIf { it != "null" }.orEmpty().trim()
        var username = meta?.optString("username")?.takeIf { it != "null" }.orEmpty().trim().lowercase()
        var avatarUrl = meta?.optString("avatar_url")?.takeIf { it.isNotBlank() && it != "null" }
        var metaCompleted = meta?.optBoolean("profile_completed", false) == true
        val role = meta?.optString("role")?.takeIf { it.isNotBlank() && it != "null" } ?: "user"

        // Save initial session first so authenticated REST check works if user_profiles table exists
        val initialSession = StoredSession(
            accessToken = token,
            refreshToken = refreshToken,
            userId = userId,
            phoneE164 = serverPhone,
            role = role,
            displayName = displayName,
            username = username,
            avatarUrl = avatarUrl,
            profileCompleted = isProfileComplete(metaCompleted, displayName)
        )
        sessionStore.saveSession(initialSession)

        // Sync username from live public.user_profiles table (actual schema: user_id, username, created_at, updated_at)
        val dbRes = http.getJson("/rest/v1/user_profiles?user_id=eq.$userId&select=user_id,username")
        if (dbRes is ApiResult.Success) {
            val arr = http.parseJsonArrayOrEmpty(dbRes.data)
            if (arr.length() > 0) {
                val row = arr.getJSONObject(0)
                val dbUsername = row.optString("username").takeIf { it != "null" }.orEmpty().trim()
                if (dbUsername.isNotBlank()) {
                    username = dbUsername
                    if (displayName.length < 2) displayName = dbUsername
                    metaCompleted = true
                }
            }
        }

        val finalSession = initialSession.copy(
            displayName = displayName,
            username = username,
            avatarUrl = avatarUrl,
            profileCompleted = isProfileComplete(metaCompleted, displayName)
        )
        sessionStore.saveSession(finalSession)
        return ApiResult.Success(finalSession)
    }

    /**
     * Validates and refreshes the stored session on app launch, syncing latest profile state
     * so returning users with complete profiles go straight to Home and incomplete users
     * are routed to first-time Profile Setup.
     */
    suspend fun refreshSessionIfNeeded(): ApiResult<StoredSession> {
        val current = sessionStore.getSession()
            ?: return ApiResult.Error("نشست فعالی وجود ندارد.", code = 401)

        if (current.role == "main_admin" && current.refreshToken.isBlank()) {
            return ApiResult.Success(current)
        }

        // First validate current access token via GET /auth/v1/user
        when (val userRes = http.getJson("/auth/v1/user", useUserToken = true)) {
            is ApiResult.Success -> {
                var updated = mergeAuthUserJson(current, userRes.data)
                if (updated.role != "main_admin") {
                    val dbRes = http.getJson("/rest/v1/user_profiles?user_id=eq.${updated.userId}&select=user_id,username")
                    if (dbRes is ApiResult.Success) {
                        val arr = http.parseJsonArrayOrEmpty(dbRes.data)
                        if (arr.length() > 0) {
                            val dbUsername = arr.getJSONObject(0)
                                .optString("username")
                                .takeIf { it != "null" }
                                .orEmpty()
                                .trim()
                            if (dbUsername.isNotBlank()) {
                                val nextName = updated.displayName.ifBlank { dbUsername }
                                updated = updated.copy(
                                    username = dbUsername,
                                    displayName = nextName,
                                    profileCompleted = isProfileComplete(true, nextName)
                                )
                            }
                        }
                    }
                }
                sessionStore.saveSession(updated)
                return ApiResult.Success(updated)
            }
            is ApiResult.Error -> {
                // If network is unreachable (no HTTP code), preserve cached session safely
                if (userRes.code == null) {
                    return ApiResult.Success(current)
                }
                if (userRes.code !in listOf(401, 403)) {
                    return ApiResult.Success(current)
                }
            }
        }

        // Access token expired/invalid — attempt real refresh using refresh_token
        if (current.refreshToken.isBlank()) {
            sessionStore.clearSession()
            return ApiResult.Error("نشست کاربری شما منقضی شده است. لطفاً دوباره وارد شوید.", code = 401)
        }

        val refreshBody = JSONObject().put("refresh_token", current.refreshToken)
        return when (val refreshRes = http.postJson("/auth/v1/token?grant_type=refresh_token", refreshBody, useUserToken = false)) {
            is ApiResult.Success -> parseAndPersistSession(refreshRes.data, current.phoneE164)
            is ApiResult.Error -> {
                if (refreshRes.code in listOf(400, 401, 403)) {
                    sessionStore.clearSession()
                    ApiResult.Error("نشست کاربری شما منقضی شده است. لطفاً دوباره وارد شوید.", code = refreshRes.code)
                } else {
                    ApiResult.Success(current)
                }
            }
        }
    }

    suspend fun fetchRemoteAuthUser(): ApiResult<UserProfile> {
        val current = sessionStore.getSession()
            ?: return ApiResult.Error("ابتدا وارد حساب کاربری شوید.", code = 401)
        return when (val res = http.getJson("/auth/v1/user", useUserToken = true)) {
            is ApiResult.Success -> {
                val obj = http.parseJsonObjectOrEmpty(res.data)
                val meta = obj.optJSONObject("user_metadata")
                val name = meta?.optString("display_name")?.takeIf { it != "null" }.orEmpty().trim()
                val username = meta?.optString("username")?.takeIf { it != "null" }.orEmpty().trim().lowercase()
                val bio = meta?.optString("bio")?.takeIf { it != "null" }.orEmpty()
                val avatar = meta?.optString("avatar_url")?.takeIf { it.isNotBlank() && it != "null" }
                val completed = isProfileComplete(meta?.optBoolean("profile_completed", false) == true, name)
                val phone = obj.optString("phone").orEmpty()
                    .let { if (it.isNotBlank() && !it.startsWith("+")) "+$it" else it }
                    .ifBlank { current.phoneE164 }
                sessionStore.updateProfileCache(name, avatar, completed, username.ifBlank { current.username })
                ApiResult.Success(
                    UserProfile(
                        userId = obj.optString("id").ifBlank { current.userId },
                        displayName = name,
                        username = username,
                        bio = bio,
                        avatarUrl = avatar,
                        phoneE164 = phone,
                        isProfileComplete = completed
                    )
                )
            }
            is ApiResult.Error -> res
        }
    }

    private fun mergeAuthUserJson(current: StoredSession, rawUserJson: String): StoredSession {
        val obj = http.parseJsonObjectOrEmpty(rawUserJson)
        val meta = obj.optJSONObject("user_metadata")
        val name = meta?.optString("display_name")?.takeIf { it != "null" }.orEmpty().trim()
            .ifBlank { current.displayName }
        val username = meta?.optString("username")?.takeIf { it != "null" }.orEmpty().trim().lowercase()
            .ifBlank { current.username }
        val avatar = if (meta != null && meta.has("avatar_url")) {
            meta.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" }
        } else {
            current.avatarUrl
        }
        val metaCompleted = meta?.optBoolean("profile_completed", false) == true || current.profileCompleted
        return current.copy(
            displayName = name,
            username = username,
            avatarUrl = avatar,
            profileCompleted = isProfileComplete(metaCompleted, name)
        )
    }

    suspend fun checkBackendConnection(): ApiResult<String> = http.checkHealth()

    suspend fun logout() {
        http.postJson("/auth/v1/logout", JSONObject(), useUserToken = true)
        sessionStore.clearSession()
    }

    companion object {
        const val PLACEHOLDER_DISPLAY_NAME = "کاربر ریتا"

        fun isProfileComplete(metadataFlag: Boolean, displayName: String): Boolean {
            val trimmed = displayName.trim()
            if (trimmed.length < 2 || trimmed == PLACEHOLDER_DISPLAY_NAME) return false
            return metadataFlag || trimmed.length >= 2
        }
    }
}
