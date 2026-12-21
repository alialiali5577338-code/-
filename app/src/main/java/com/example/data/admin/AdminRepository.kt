package com.example.data.admin

import com.example.core.config.RitaConfig
import com.example.core.network.ApiResult
import com.example.core.network.ArianetHttpClient
import com.example.core.security.EncryptedSessionStore
import com.example.core.security.StoredSession
import com.example.data.model.AdminAuditLog
import com.example.data.model.AdminStats
import com.example.data.model.AdminUserRow
import com.example.data.model.UserReport
import org.json.JSONObject

data class AdminInitStatus(
    val isAdminPhone: Boolean,
    val isInitialized: Boolean
)

data class AdminPhoneChangeChallenge(
    val newPhone: String,
    val newPhoneE164: String,
    val messageFa: String
)

/**
 * Dedicated Main Administrator Repository.
 * Password-only authentication (NO SMS OTP required) verified strictly by the server-side
 * `admin-auth` Edge Function.
 * - Never stores plaintext passwords anywhere in the app or local storage.
 * - Never grants administrator role from frontend phone-number comparison alone.
 * - Never exposes private messages, calls, OTPs, passwords, or private contact lists.
 */
class AdminRepository(
    private val http: ArianetHttpClient,
    private val sessionStore: EncryptedSessionStore
) {
    /**
     * Checks with the server whether the given phone is the fixed admin account and whether
     * first-time password setup has already been permanently completed.
     */
    suspend fun checkAdminStatus(rawPhone: String): ApiResult<AdminInitStatus> {
        val normalized = com.example.core.phone.PhoneNormalizer.normalizeGenericAdminPhone(rawPhone)
        val payload = JSONObject()
            .put("action", "check_status")
            .put("phone", normalized)

        return when (val res = http.postJson(RitaConfig.FN_ADMIN_AUTH, payload, useUserToken = false)) {
            is ApiResult.Success -> {
                val obj = http.parseJsonObjectOrEmpty(res.data)
                if (!obj.optBoolean("ok", false)) {
                    return ApiResult.Error(obj.optString("error").ifBlank { "بررسی وضعیت حساب مدیر ناموفق بود." })
                }
                ApiResult.Success(
                    AdminInitStatus(
                        isAdminPhone = obj.optBoolean("is_admin_phone", false),
                        isInitialized = obj.optBoolean("is_initialized", false)
                    )
                )
            }
            is ApiResult.Error -> ApiResult.Error(
                messageFa = if (res.code == 404) {
                    "تابع امنیتی admin-auth هنوز روی سرور Arianet مستقر نشده است. برای راه‌اندازی و ورود مدیر، ابتدا backend/admin_auth_setup.sql را اجرا و admin-auth را با --no-verify-jwt مستقر کنید."
                } else res.messageFa,
                code = res.code,
                isNotConfigured = res.code == 404 || res.isNotConfigured,
                errorCode = res.errorCode
            )
        }
    }

    /**
     * One-time first-time password creation for the administrator phone (default: 09107677699).
     * Permanently locked server-side once `is_initialized = true` is saved.
     */
    suspend fun setupInitialPassword(
        rawPhone: String,
        newPassword: String,
        confirmPassword: String
    ): ApiResult<StoredSession> {
        val normalized = com.example.core.phone.PhoneNormalizer.normalizeGenericAdminPhone(rawPhone)
        val expected = com.example.core.phone.PhoneNormalizer.normalizeGenericAdminPhone(sessionStore.getKnownAdminPhone())
        if (normalized != expected) {
            return ApiResult.Error("این شماره مجاز به راه‌اندازی حساب مدیریت نیست.", code = 403)
        }
        if (newPassword.length < 10) {
            return ApiResult.Error("رمز عبور مدیر باید حداقل ۱۰ کاراکتر باشد.")
        }
        if (newPassword != confirmPassword) {
            return ApiResult.Error("رمز عبور جدید و تکرار آن یکسان نیستند.")
        }

        val payload = JSONObject()
            .put("action", "setup_password")
            .put("phone", normalized)
            .put("new_password", newPassword)
            .put("confirm_password", confirmPassword)

        return when (val res = http.postJson(RitaConfig.FN_ADMIN_AUTH, payload, useUserToken = false)) {
            is ApiResult.Success -> parseAdminSession(res.data, normalized)
            is ApiResult.Error -> ApiResult.Error(
                messageFa = if (res.code == 404) {
                    "تابع امنیتی admin-auth هنوز روی سرور Arianet مستقر نشده است. ایجاد رمز عبور مدیر فقط روی سرور واقعی انجام می‌شود."
                } else res.messageFa,
                code = res.code,
                isNotConfigured = res.code == 404 || res.isNotConfigured,
                errorCode = res.errorCode
            )
        }
    }

    /**
     * Authenticates the EXISTING administrator account directly against Arianet's live native Auth
     * endpoint (`POST /auth/v1/token?grant_type=password`) without creating, resetting, or overwriting
     * any password or calling placeholder Edge Functions.
     * Administrator role is verified strictly server-side via the existing live RPCs
     * (`/rest/v1/rpc/is_active_admin` and `/rest/v1/rpc/is_app_admin`) and `public.profiles`.
     */
    suspend fun loginAdmin(phone: String, password: String): ApiResult<StoredSession> {
        val normalizedDisplay = com.example.core.phone.PhoneNormalizer.normalizeGenericAdminPhone(phone)
        val e164 = com.example.core.phone.PhoneNormalizer.toE164ForAdminPhone(phone)
        if (e164.isBlank() || password.isBlank()) {
            return ApiResult.Error("شماره مدیر و رمز عبور را وارد کنید.")
        }

        val payload = JSONObject()
            .put("phone", e164)
            .put("password", password)

        val authRes = http.postJson(
            path = "/auth/v1/token?grant_type=password",
            payload = payload,
            useUserToken = false
        )

        val authObj = when (authRes) {
            is ApiResult.Success -> http.parseJsonObjectOrEmpty(authRes.data)
            is ApiResult.Error -> {
                val msg = when {
                    authRes.errorCode == "invalid_credentials" || authRes.code == 400 || authRes.code == 401 ->
                        "اطلاعات ورود مدیر نادرست است. اگر حساب مدیر فعلی با ایمیل (به‌جای شماره تلفن) در Arianet ثبت شده است، امکان ورود با شماره تلفن وجود ندارد."
                    authRes.code == 429 ->
                        "تعداد تلاش‌های ورود بیش از حد مجاز است. لطفاً کمی بعد دوباره تلاش کنید."
                    else -> authRes.messageFa
                }
                return ApiResult.Error(msg, code = authRes.code, errorCode = authRes.errorCode)
            }
        }

        val accessToken = authObj.optString("access_token")
        val refreshToken = authObj.optString("refresh_token")
        val userObj = authObj.optJSONObject("user")
        val userId = userObj?.optString("id").orEmpty()
        if (accessToken.isBlank() || userId.isBlank()) {
            return ApiResult.Error("نشست معتبری از سیستم احراز هویت Arianet دریافت نشد.")
        }

        // Verify admin privilege strictly on the live server using existing RPCs & profiles table
        val isActiveAdmin = checkBooleanRpc("/rest/v1/rpc/is_active_admin", accessToken)
        val isAppAdmin = if (isActiveAdmin == true) true else checkBooleanRpc("/rest/v1/rpc/is_app_admin", accessToken)

        var profileName = ""
        var profileStatus = ""
        val profileRes = http.getJsonWithToken(
            path = "/rest/v1/profiles?id=eq.$userId&select=id,full_name,phone,role,status",
            bearerToken = accessToken
        )
        if (profileRes is ApiResult.Success) {
            val arr = http.parseJsonArrayOrEmpty(profileRes.data)
            val row = arr.optJSONObject(0)
            if (row != null) {
                profileName = row.optString("full_name").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                profileStatus = row.optString("status").takeIf { it.isNotBlank() && it != "null" }.orEmpty().lowercase()
            }
        }

        val isSuspended = profileStatus == "suspended" || profileStatus == "banned" || profileStatus == "disabled"
        if (isSuspended) {
            return ApiResult.Error("حساب کاربری غیرفعال یا مسدود شده است.", code = 403)
        }
        if (isActiveAdmin != true && isAppAdmin != true) {
            return ApiResult.Error("این حساب مجوز مدیریت فعال در سرور Arianet ندارد.", code = 403)
        }

        val session = StoredSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            userId = userId,
            phoneE164 = normalizedDisplay.ifBlank { e164 },
            role = "main_admin",
            displayName = profileName.ifBlank { "مدیر اصلی ریتا" },
            profileCompleted = true
        )
        sessionStore.saveSession(session)
        sessionStore.setKnownAdminPhone(normalizedDisplay.ifBlank { RitaConfig.MAIN_ADMIN_PHONE_DISPLAY })
        return ApiResult.Success(session)
    }

    private suspend fun checkBooleanRpc(rpcPath: String, bearerToken: String): Boolean? {
        return when (val res = http.postJsonWithToken(rpcPath, JSONObject(), bearerToken)) {
            is ApiResult.Success -> {
                val trimmed = res.data.trim().lowercase()
                when (trimmed) {
                    "true" -> true
                    "false" -> false
                    else -> null
                }
            }
            is ApiResult.Error -> null
        }
    }

    /**
     * Strictly verifies on the Arianet backend whether the currently signed-in session belongs to
     * an active administrator account associated with the administrator phone number (default 09107677699).
     * Never relies solely on frontend flags or local storage.
     */
    suspend fun verifyActiveAdminAccess(): ApiResult<Boolean> {
        val session = sessionStore.getSession() ?: return ApiResult.Success(false)
        if (session.accessToken.isBlank() || session.userId.isBlank()) {
            return ApiResult.Success(false)
        }
        val activeAdminPhone = sessionStore.getKnownAdminPhone()
        if (!com.example.core.phone.PhoneNormalizer.isAdminPhone(session.phoneE164, activeAdminPhone)) {
            return ApiResult.Success(false)
        }

        val isActiveAdmin = checkBooleanRpc("/rest/v1/rpc/is_active_admin", session.accessToken)
        val isAppAdmin = if (isActiveAdmin == true) true else checkBooleanRpc("/rest/v1/rpc/is_app_admin", session.accessToken)
        if (isActiveAdmin == null && isAppAdmin == null) {
            return ApiResult.Error("امکان بررسی مجوز مدیریت روی سرور Arianet وجود ندارد. اتصال اینترنت را بررسی کنید.")
        }
        if (isActiveAdmin != true && isAppAdmin != true) {
            return ApiResult.Success(false)
        }

        val profileRes = http.getJsonWithToken(
            path = "/rest/v1/profiles?id=eq.${session.userId}&select=id,status",
            bearerToken = session.accessToken
        )
        if (profileRes is ApiResult.Success) {
            val status = http.parseJsonArrayOrEmpty(profileRes.data)
                .optJSONObject(0)
                ?.optString("status")
                ?.lowercase()
                .orEmpty()
            if (status == "suspended" || status == "banned" || status == "disabled") {
                return ApiResult.Success(false)
            }
        }
        return ApiResult.Success(true)
    }

    private fun parseAdminSession(rawJson: String, normalizedPhone: String): ApiResult<StoredSession> {
        val obj = http.parseJsonObjectOrEmpty(rawJson)
        if (!obj.optBoolean("ok", false)) {
            return ApiResult.Error(obj.optString("error").ifBlank { "احراز هویت مدیر تأیید نشد." })
        }
        val token = obj.optString("access_token")
        val userId = obj.optString("user_id")
        val role = obj.optString("role")
        if (role != "main_admin") {
            return ApiResult.Error("دسترسی مدیریتی توسط سرور تأیید نشده است.", code = 403)
        }
        if (token.isBlank() || userId.isBlank()) {
            return ApiResult.Error(
                "احراز هویت مدیر تأیید شد اما توکن نشست از سرور صادر نشد.",
                isNotConfigured = true
            )
        }
        val serverPhone = obj.optString("admin_phone").ifBlank { normalizedPhone }
        val session = StoredSession(
            accessToken = token,
            refreshToken = obj.optString("refresh_token"),
            userId = userId,
            phoneE164 = serverPhone,
            role = "main_admin",
            displayName = "مدیر اصلی ریتا",
            profileCompleted = true
        )
        sessionStore.saveSession(session)
        sessionStore.setKnownAdminPhone(serverPhone)
        return ApiResult.Success(session)
    }

    suspend fun getAdminInfo(): ApiResult<String> {
        val payload = JSONObject().put("action", "get_info")
        return when (val res = http.postJson(RitaConfig.FN_ADMIN_AUTH, payload, useUserToken = true)) {
            is ApiResult.Success -> {
                val obj = http.parseJsonObjectOrEmpty(res.data)
                if (obj.optBoolean("ok", false)) {
                    val phone = obj.optString("admin_phone").ifBlank { sessionStore.getKnownAdminPhone() }
                    sessionStore.setKnownAdminPhone(phone)
                    sessionStore.updateSessionPhone(phone)
                    ApiResult.Success(phone)
                } else {
                    ApiResult.Error(obj.optString("error").ifBlank { "دریافت اطلاعات مدیر ناموفق بود." })
                }
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun requestPhoneChange(
        currentPassword: String,
        newPhone: String
    ): ApiResult<AdminPhoneChangeChallenge> {
        val normalized = com.example.core.phone.PhoneNormalizer.normalizeGenericAdminPhone(newPhone)
        if (currentPassword.isBlank()) return ApiResult.Error("رمز عبور فعلی مدیر الزامی است.")
        if (normalized.length < 10) return ApiResult.Error("شماره تلفن جدید معتبر نیست.")
        val payload = JSONObject()
            .put("action", "request_phone_change")
            .put("current_password", currentPassword)
            .put("new_phone", normalized)

        return when (val res = http.postJson(RitaConfig.FN_ADMIN_AUTH, payload, useUserToken = true)) {
            is ApiResult.Success -> {
                val obj = http.parseJsonObjectOrEmpty(res.data)
                if (obj.optBoolean("ok", false)) {
                    ApiResult.Success(
                        AdminPhoneChangeChallenge(
                            newPhone = obj.optString("new_phone", normalized),
                            newPhoneE164 = obj.optString("new_phone_e164", normalized),
                            messageFa = obj.optString("message", "کد تأیید پیامکی به شماره جدید ارسال شد.")
                        )
                    )
                } else {
                    ApiResult.Error(obj.optString("error").ifBlank { "ارسال کد تأیید ناموفق بود." })
                }
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun verifyPhoneChange(
        newPhone: String,
        otpCode: String
    ): ApiResult<Pair<String, String>> {
        val digits = com.example.core.phone.PhoneNormalizer.toLatinDigits(otpCode).filter { it.isDigit() }
        if (digits.length != 6) return ApiResult.Error("کد تأیید باید ۶ رقم باشد.")
        val payload = JSONObject()
            .put("action", "verify_phone_change")
            .put("new_phone", newPhone)
            .put("otp_code", digits)

        return when (val res = http.postJson(RitaConfig.FN_ADMIN_AUTH, payload, useUserToken = true)) {
            is ApiResult.Success -> {
                val obj = http.parseJsonObjectOrEmpty(res.data)
                if (obj.optBoolean("ok", false)) {
                    val updatedPhone = obj.optString("admin_phone", newPhone)
                    sessionStore.setKnownAdminPhone(updatedPhone)
                    sessionStore.updateSessionPhone(updatedPhone)
                    ApiResult.Success(
                        updatedPhone to obj.optString("message", "شماره مدیر با موفقیت تأیید و به‌روزرسانی شد.")
                    )
                } else {
                    ApiResult.Error(obj.optString("error").ifBlank { "تأیید شماره جدید ناموفق بود." })
                }
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): ApiResult<String> {
        if (currentPassword.isBlank()) return ApiResult.Error("رمز عبور فعلی الزامی است.")
        if (newPassword.length < 10) return ApiResult.Error("رمز عبور جدید باید حداقل ۱۰ کاراکتر باشد.")
        if (newPassword != confirmPassword) return ApiResult.Error("رمز عبور جدید و تکرار آن یکسان نیستند.")
        if (newPassword == currentPassword) return ApiResult.Error("رمز عبور جدید باید با رمز فعلی متفاوت باشد.")
        val payload = JSONObject()
            .put("action", "change_password")
            .put("current_password", currentPassword)
            .put("new_password", newPassword)
            .put("confirm_password", confirmPassword)

        return when (val res = http.postJson(RitaConfig.FN_ADMIN_AUTH, payload, useUserToken = true)) {
            is ApiResult.Success -> {
                val obj = http.parseJsonObjectOrEmpty(res.data)
                if (obj.optBoolean("ok", false)) {
                    ApiResult.Success(obj.optString("message", "رمز عبور با موفقیت تغییر کرد."))
                } else {
                    ApiResult.Error(obj.optString("error").ifBlank { "تغییر رمز عبور ناموفق بود." })
                }
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun fetchStats(): ApiResult<AdminStats> {
        val payload = JSONObject().put("action", "stats")
        return when (val res = http.postJson(RitaConfig.FN_ADMIN_PANEL, payload)) {
            is ApiResult.Success -> {
                val obj = http.parseJsonObjectOrEmpty(res.data)
                ApiResult.Success(
                    AdminStats(
                        totalUsers = obj.optInt("total_users"),
                        activeUsers = obj.optInt("active_users"),
                        suspendedUsers = obj.optInt("suspended_users"),
                        pendingReports = obj.optInt("pending_reports"),
                        totalAnnouncements = obj.optInt("total_announcements")
                    )
                )
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun listUsers(query: String = ""): ApiResult<List<AdminUserRow>> {
        val payload = JSONObject().put("action", "list_users").put("query", query)
        return when (val res = http.postJson(RitaConfig.FN_ADMIN_PANEL, payload)) {
            is ApiResult.Success -> {
                val arr = http.parseJsonObjectOrEmpty(res.data).optJSONArray("users")
                val list = mutableListOf<AdminUserRow>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        list.add(
                            AdminUserRow(
                                userId = o.optString("user_id"),
                                displayName = o.optString("display_name", "کاربر ریتا"),
                                status = o.optString("status", "active"),
                                createdAt = o.optString("created_at")
                            )
                        )
                    }
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun setUserStatus(targetUserId: String, status: String): ApiResult<Unit> {
        val payload = JSONObject()
            .put("action", "set_user_status")
            .put("target_user_id", targetUserId)
            .put("status", status)
        return when (val res = http.postJson(RitaConfig.FN_ADMIN_PANEL, payload)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
        }
    }

    suspend fun listReports(): ApiResult<List<UserReport>> {
        val payload = JSONObject().put("action", "list_reports")
        return when (val res = http.postJson(RitaConfig.FN_ADMIN_PANEL, payload)) {
            is ApiResult.Success -> {
                val arr = http.parseJsonObjectOrEmpty(res.data).optJSONArray("reports")
                val list = mutableListOf<UserReport>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        list.add(
                            UserReport(
                                id = o.optString("id"),
                                reporterId = o.optString("reporter_id"),
                                reportedUserId = o.optString("reported_user_id"),
                                reason = o.optString("reason"),
                                details = o.optString("details"),
                                status = o.optString("status"),
                                createdAt = o.optString("created_at")
                            )
                        )
                    }
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun resolveReport(reportId: String, status: String): ApiResult<Unit> {
        val payload = JSONObject()
            .put("action", "resolve_report")
            .put("report_id", reportId)
            .put("status", status)
        return when (val res = http.postJson(RitaConfig.FN_ADMIN_PANEL, payload)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
        }
    }

    suspend fun publishAnnouncement(title: String, body: String): ApiResult<Unit> {
        val payload = JSONObject()
            .put("action", "publish_announcement")
            .put("title", title.trim())
            .put("body", body.trim())
        return when (val res = http.postJson(RitaConfig.FN_ADMIN_PANEL, payload)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
        }
    }

    suspend fun fetchAuditLogs(): ApiResult<List<AdminAuditLog>> {
        val payload = JSONObject().put("action", "audit_logs")
        return when (val res = http.postJson(RitaConfig.FN_ADMIN_PANEL, payload)) {
            is ApiResult.Success -> {
                val arr = http.parseJsonObjectOrEmpty(res.data).optJSONArray("logs")
                val list = mutableListOf<AdminAuditLog>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        list.add(
                            AdminAuditLog(
                                id = o.optString("id"),
                                action = o.optString("action"),
                                targetUserId = o.optString("target_user_id").takeIf { it.isNotBlank() && it != "null" },
                                createdAt = o.optString("created_at")
                            )
                        )
                    }
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> res
        }
    }
}
