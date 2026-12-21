package com.example.data.profile

import android.content.Context
import android.net.Uri
import com.example.core.config.RitaConfig
import com.example.core.network.ApiResult
import com.example.core.network.ArianetHttpClient
import com.example.core.security.EncryptedSessionStore
import com.example.core.validation.UsernameValidator
import com.example.data.auth.AuthRepository
import com.example.data.model.BlockedUser
import com.example.data.model.PrivacySettings
import com.example.data.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder

class ProfileRepository(
    private val context: Context,
    private val http: ArianetHttpClient,
    private val sessionStore: EncryptedSessionStore
) {
    suspend fun fetchMyProfile(): ApiResult<UserProfile> {
        val session = sessionStore.getSession()
            ?: return ApiResult.Error("ابتدا وارد حساب کاربری شوید.")

        // 1. Read authoritative username from live public.user_profiles (schema: user_id, username, created_at, updated_at)
        var dbUsername = ""
        val dbRes = http.getJson("/rest/v1/user_profiles?user_id=eq.${session.userId}&select=user_id,username")
        if (dbRes is ApiResult.Success) {
            val arr = http.parseJsonArrayOrEmpty(dbRes.data)
            if (arr.length() > 0) {
                dbUsername = arr.getJSONObject(0)
                    .optString("username")
                    .takeIf { it != "null" }
                    .orEmpty()
                    .trim()
            }
        }

        // 2. Read display_name, bio, and avatar_url from Arianet Auth user_metadata
        return when (val authRes = http.getJson("/auth/v1/user", useUserToken = true)) {
            is ApiResult.Success -> {
                val obj = http.parseJsonObjectOrEmpty(authRes.data)
                val meta = obj.optJSONObject("user_metadata")
                val metaUsername = meta?.optString("username")?.takeIf { it != "null" }.orEmpty().trim()
                val username = dbUsername.ifBlank { metaUsername }.ifBlank { session.username }
                val rawDisplayName = meta?.optString("display_name")?.takeIf { it != "null" }.orEmpty().trim()
                val displayName = rawDisplayName.ifBlank { username }
                val bio = meta?.optString("bio")?.takeIf { it != "null" }.orEmpty()
                val avatarUrl = meta?.optString("avatar_url")?.takeIf { it.isNotBlank() && it != "null" }
                val completed = AuthRepository.isProfileComplete(
                    meta?.optBoolean("profile_completed", false) == true || username.isNotBlank(),
                    displayName
                )
                sessionStore.updateProfileCache(displayName, avatarUrl, completed, username)
                ApiResult.Success(
                    UserProfile(
                        userId = obj.optString("id").ifBlank { session.userId },
                        displayName = displayName,
                        username = username,
                        bio = bio,
                        avatarUrl = avatarUrl,
                        phoneE164 = session.phoneE164,
                        isProfileComplete = completed
                    )
                )
            }
            is ApiResult.Error -> {
                if (dbUsername.isNotBlank()) {
                    val displayName = session.displayName.ifBlank { dbUsername }
                    sessionStore.updateProfileCache(displayName, session.avatarUrl, true, dbUsername)
                    ApiResult.Success(
                        UserProfile(
                            userId = session.userId,
                            displayName = displayName,
                            username = dbUsername,
                            avatarUrl = session.avatarUrl,
                            phoneE164 = session.phoneE164,
                            isProfileComplete = true
                        )
                    )
                } else {
                    authRes
                }
            }
        }
    }

    suspend fun saveProfileAndCompleteSetup(
        displayName: String,
        bio: String,
        avatarUrl: String? = null,
        removeAvatar: Boolean = false
    ): ApiResult<UserProfile> {
        val session = sessionStore.getSession()
            ?: return ApiResult.Error("ابتدا وارد حساب کاربری شوید.")
        val trimmedName = displayName.trim()
        if (trimmedName.length < 2) return ApiResult.Error("نام نمایشی باید حداقل ۲ کاراکتر باشد.")
        if (trimmedName.length > 50) return ApiResult.Error("نام نمایشی نمی‌تواند بیشتر از ۵۰ کاراکتر باشد.")
        val trimmedBio = bio.trim().take(160)
        val finalAvatar: String? = when {
            removeAvatar -> null
            avatarUrl != null -> avatarUrl.takeIf { it.isNotBlank() }
            else -> session.avatarUrl
        }

        // Save display profile fields in Arianet Auth user_metadata (live public.user_profiles stores only user_id & username)
        val metadataObj = JSONObject()
            .put("display_name", trimmedName)
            .put("bio", trimmedBio)
            .put("avatar_url", finalAvatar.orEmpty())
            .put("profile_completed", true)
            .apply {
                if (session.username.isNotBlank()) put("username", session.username)
            }
        val authUpdatePayload = JSONObject().put("data", metadataObj)

        val authUpdateRes = http.putJson("/auth/v1/user", authUpdatePayload, useUserToken = true)
        if (authUpdateRes is ApiResult.Error) {
            return authUpdateRes
        }

        sessionStore.updateProfileCache(trimmedName, finalAvatar, true, session.username)
        return ApiResult.Success(
            UserProfile(
                userId = session.userId,
                displayName = trimmedName,
                username = session.username,
                bio = trimmedBio,
                avatarUrl = finalAvatar,
                phoneE164 = session.phoneE164,
                isProfileComplete = true
            )
        )
    }

    /**
     * Validates, checks uniqueness, and saves a Persian or English username directly into
     * the live `public.user_profiles` table (`user_id`, `username`, `created_at`, `updated_at`)
     * using the authenticated user's actual `session.userId` and JWT Bearer token.
     */
    suspend fun claimUniqueUsername(rawUsername: String): ApiResult<UserProfile> {
        val session = sessionStore.getSession()
            ?: return ApiResult.Error("ابتدا وارد حساب کاربری شوید.", code = 401)
        if (session.userId.isBlank() || session.accessToken.isBlank()) {
            return ApiResult.Error("نشست کاربری معتبر نیست. لطفاً دوباره وارد شوید.", code = 401)
        }

        val validation = UsernameValidator.validate(rawUsername)
        if (!validation.isValid) {
            return ApiResult.Error(validation.errorMessageFa ?: "نام کاربری نامعتبر است.")
        }
        val normalized = validation.normalized
        val encodedUsername = URLEncoder.encode(normalized, "UTF-8").replace("+", "%20")

        // 1. Check uniqueness against live public.user_profiles (exact match on normalized Persian/English handle)
        val checkRes = http.getJson(
            path = "/rest/v1/user_profiles?username=eq.$encodedUsername&select=user_id,username",
            useUserToken = true
        )
        when (checkRes) {
            is ApiResult.Success -> {
                val arr = http.parseJsonArrayOrEmpty(checkRes.data)
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONObject(i) ?: continue
                    val existingOwner = row.optString("user_id")
                    if (existingOwner.isNotBlank() && existingOwner != session.userId) {
                        return ApiResult.Error(
                            messageFa = "این نام کاربری قبلاً ثبت شده است. لطفاً نام کاربری دیگری انتخاب کنید.",
                            code = 409,
                            errorCode = "username_taken"
                        )
                    }
                }
            }
            is ApiResult.Error -> {
                return ApiResult.Error(
                    messageFa = when {
                        checkRes.code == 401 || checkRes.code == 403 || checkRes.errorCode == "42501" ->
                            "دسترسی خواندن جدول user_profiles در سرور Arianet مجاز نیست. لطفاً سیاست‌های RLS را بررسی کنید."
                        checkRes.code == 404 || checkRes.errorCode == "PGRST205" ->
                            "جدول user_profiles در پایگاه‌داده Arianet یافت نشد."
                        else -> checkRes.messageFa
                    },
                    code = checkRes.code,
                    isNotConfigured = checkRes.isNotConfigured,
                    errorCode = checkRes.errorCode
                )
            }
        }

        // 2. Check whether this authenticated user already has a row in public.user_profiles
        val existingSelfRes = http.getJson(
            path = "/rest/v1/user_profiles?user_id=eq.${session.userId}&select=user_id,username",
            useUserToken = true
        )
        val hasExistingRow = when (existingSelfRes) {
            is ApiResult.Success -> http.parseJsonArrayOrEmpty(existingSelfRes.data).length() > 0
            is ApiResult.Error -> return ApiResult.Error(
                messageFa = when {
                    existingSelfRes.code == 401 || existingSelfRes.code == 403 || existingSelfRes.errorCode == "42501" ->
                        "دسترسی بررسی حساب کاربری در جدول user_profiles مجاز نیست. لطفاً سیاست‌های RLS را بررسی کنید."
                    else -> existingSelfRes.messageFa
                },
                code = existingSelfRes.code,
                isNotConfigured = existingSelfRes.isNotConfigured,
                errorCode = existingSelfRes.errorCode
            )
        }

        // 3. Save ONLY the real schema columns (user_id, username) using PATCH or POST
        val writeRes = if (hasExistingRow) {
            http.patchJson(
                path = "/rest/v1/user_profiles?user_id=eq.${session.userId}",
                payload = JSONObject().put("username", normalized),
                useUserToken = true,
                preferHeader = "return=representation"
            )
        } else {
            http.postJson(
                path = "/rest/v1/user_profiles",
                payload = JSONObject()
                    .put("user_id", session.userId)
                    .put("username", normalized),
                useUserToken = true,
                preferHeader = "return=representation"
            )
        }

        when (writeRes) {
            is ApiResult.Error -> {
                val isDuplicate = writeRes.code == 409 || writeRes.errorCode == "23505"
                val isPermission = writeRes.code == 401 || writeRes.code == 403 || writeRes.errorCode == "42501"
                return ApiResult.Error(
                    messageFa = when {
                        isDuplicate -> "این نام کاربری قبلاً ثبت شده است. لطفاً نام کاربری دیگری انتخاب کنید."
                        isPermission -> "دسترسی ذخیره در جدول user_profiles رد شد (خطای RLS/مجوز). لطفاً سیاست‌های INSERT و UPDATE برای کاربر احراز هویت‌شده را بررسی کنید."
                        else -> writeRes.messageFa
                    },
                    code = writeRes.code,
                    isNotConfigured = writeRes.isNotConfigured,
                    errorCode = if (isDuplicate) "username_taken" else writeRes.errorCode
                )
            }
            is ApiResult.Success -> {
                // Verify row was actually returned (guards against silent 0-row PATCH blocked by RLS)
                val rows = http.parseJsonArrayOrEmpty(writeRes.data)
                if (rows.length() == 0) {
                    return ApiResult.Error(
                        messageFa = "ذخیره نام کاربری در جدول user_profiles تأیید نشد. لطفاً دسترسی‌های RLS جدول را بررسی کنید.",
                        code = 403,
                        errorCode = "rls_blocked"
                    )
                }
            }
        }

        // 4. Best-effort mirror to Arianet Auth user_metadata (public.user_profiles remains authoritative)
        val nextDisplayName = session.displayName.trim()
            .takeIf { it.length >= 2 && it != AuthRepository.PLACEHOLDER_DISPLAY_NAME }
            ?: normalized
        val metadataObj = JSONObject()
            .put("username", normalized)
            .put("display_name", nextDisplayName)
            .put("profile_completed", true)
        http.putJson("/auth/v1/user", JSONObject().put("data", metadataObj), useUserToken = true)

        sessionStore.updateProfileCache(nextDisplayName, session.avatarUrl, true, normalized)
        return ApiResult.Success(
            UserProfile(
                userId = session.userId,
                displayName = nextDisplayName,
                username = normalized,
                avatarUrl = session.avatarUrl,
                phoneE164 = session.phoneE164,
                isProfileComplete = true
            )
        )
    }

    suspend fun updateProfile(
        displayName: String,
        bio: String,
        avatarUrl: String? = null,
        removeAvatar: Boolean = false
    ): ApiResult<UserProfile> = saveProfileAndCompleteSetup(displayName, bio, avatarUrl, removeAvatar)

    suspend fun uploadAvatar(imageUri: Uri): ApiResult<String> {
        val session = sessionStore.getSession()
            ?: return ApiResult.Error("ابتدا وارد حساب کاربری شوید.")
        val bytes = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
            } catch (_: Exception) {
                null
            }
        } ?: return ApiResult.Error("خواندن تصویر انتخاب‌شده ممکن نشد.")

        if (bytes.isEmpty()) {
            return ApiResult.Error("فایل تصویر انتخاب‌شده خالی یا نامعتبر است.")
        }
        if (bytes.size > 5 * 1024 * 1024) {
            return ApiResult.Error("حجم تصویر باید کمتر از ۵ مگابایت باشد.")
        }
        val mimeType = context.contentResolver.getType(imageUri) ?: "image/jpeg"
        val ext = when {
            mimeType.contains("png", ignoreCase = true) -> "png"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            else -> "jpg"
        }
        val storagePath = "avatars/${session.userId}/avatar_${System.currentTimeMillis()}.$ext"
        return when (val res = http.uploadBinary(storagePath, bytes, mimeType)) {
            is ApiResult.Success -> {
                val publicUrl = "${RitaConfig.arianetUrl}/storage/v1/object/public/$storagePath"
                ApiResult.Success(publicUrl)
            }
            is ApiResult.Error -> {
                val isBucketMissing = res.code == 404 ||
                    res.errorCode?.equals("bucket_not_found", ignoreCase = true) == true ||
                    res.messageFa.contains("bucket", ignoreCase = true)
                if (isBucketMissing) {
                    ApiResult.Error(
                        messageFa = "آپلود تصویر ناموفق بود: سطل ذخیره‌سازی «avatars» هنوز در بخش Storage داشبورد Arianet ساخته نشده است. می‌توانید فعلاً بدون تصویر ادامه دهید یا دوباره تلاش کنید.",
                        code = res.code,
                        isNotConfigured = true,
                        errorCode = "bucket_not_found"
                    )
                } else {
                    ApiResult.Error(
                        messageFa = "آپلود تصویر پروفایل ناموفق بود: ${res.messageFa}",
                        code = res.code,
                        isNotConfigured = res.isNotConfigured,
                        errorCode = res.errorCode
                    )
                }
            }
        }
    }

    suspend fun fetchPrivacySettings(): ApiResult<PrivacySettings> {
        val session = sessionStore.getSession()
            ?: return ApiResult.Success(PrivacySettings(allowContactDiscovery = sessionStore.isContactDiscoveryEnabled()))
        val path = "/rest/v1/contact_discovery_settings?user_id=eq.${session.userId}&select=*"
        return when (val res = http.getJson(path)) {
            is ApiResult.Success -> {
                val arr = http.parseJsonArrayOrEmpty(res.data)
                if (arr.length() == 0) return ApiResult.Success(PrivacySettings())
                val o = arr.getJSONObject(0)
                val settings = PrivacySettings(
                    allowContactDiscovery = o.optBoolean("allow_contact_discovery", true),
                    allowExactPhoneSearch = o.optBoolean("allow_exact_phone_search", true),
                    showOnlineStatus = o.optBoolean("show_online_status", true),
                    showLastSeen = o.optBoolean("show_last_seen", true),
                    notificationsEnabled = o.optBoolean("notifications_enabled", true)
                )
                sessionStore.setContactDiscoveryEnabled(settings.allowContactDiscovery)
                ApiResult.Success(settings)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun savePrivacySettings(settings: PrivacySettings): ApiResult<Unit> {
        sessionStore.setContactDiscoveryEnabled(settings.allowContactDiscovery)
        val session = sessionStore.getSession() ?: return ApiResult.Error("ابتدا وارد شوید.")
        val payload = JSONObject()
            .put("allow_contact_discovery", settings.allowContactDiscovery)
            .put("allow_exact_phone_search", settings.allowExactPhoneSearch)
            .put("show_online_status", settings.showOnlineStatus)
            .put("show_last_seen", settings.showLastSeen)
            .put("notifications_enabled", settings.notificationsEnabled)
        val path = "/rest/v1/contact_discovery_settings?user_id=eq.${session.userId}"
        return when (val res = http.patchJson(path, payload)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
        }
    }

    suspend fun fetchBlockedUsers(): ApiResult<List<BlockedUser>> {
        val session = sessionStore.getSession() ?: return ApiResult.Success(emptyList())
        val path = "/rest/v1/user_blocks?blocker_id=eq.${session.userId}&select=blocked_id,created_at"
        return when (val res = http.getJson(path)) {
            is ApiResult.Success -> {
                val arr = http.parseJsonArrayOrEmpty(res.data)
                val list = mutableListOf<BlockedUser>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(
                        BlockedUser(
                            userId = o.optString("blocked_id"),
                            displayName = "کاربر مسدودشده",
                            blockedAt = o.optString("created_at")
                        )
                    )
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun blockUser(targetUserId: String): ApiResult<Unit> {
        val session = sessionStore.getSession() ?: return ApiResult.Error("ابتدا وارد شوید.")
        val payload = JSONObject()
            .put("blocker_id", session.userId)
            .put("blocked_id", targetUserId)
        return when (val res = http.postJson("/rest/v1/user_blocks", payload)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
        }
    }

    suspend fun unblockUser(targetUserId: String): ApiResult<Unit> {
        val session = sessionStore.getSession() ?: return ApiResult.Error("ابتدا وارد شوید.")
        val path = "/rest/v1/user_blocks?blocker_id=eq.${session.userId}&blocked_id=eq.$targetUserId"
        return when (val res = http.deleteJson(path)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
        }
    }

    suspend fun requestAccountDeletion(): ApiResult<Unit> {
        val session = sessionStore.getSession() ?: return ApiResult.Error("ابتدا وارد شوید.")
        val payload = JSONObject().put("status", "deleted_requested")
        return when (val res = http.patchJson("/rest/v1/users?id=eq.${session.userId}", payload)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
        }
    }
}
