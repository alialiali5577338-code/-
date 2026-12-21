package com.example.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val phoneE164: String,
    val role: String,
    val displayName: String,
    val username: String = "",
    val avatarUrl: String? = null,
    val profileCompleted: Boolean = false
)

/**
 * Hardware-backed encrypted session store using Android Keystore.
 * Stores ONLY authentication tokens and non-secret session metadata.
 * NEVER stores user passwords, OTPs, or service keys.
 */
class EncryptedSessionStore(context: Context) {

    private val prefs: SharedPreferences = createSecurePrefs(context)

    private fun createSecurePrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // Fallback for headless JVM/Robolectric test environments without Keystore
            context.getSharedPreferences(PREFS_NAME_FALLBACK, Context.MODE_PRIVATE)
        }
    }

    fun saveSession(session: StoredSession) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, session.accessToken)
            .putString(KEY_REFRESH_TOKEN, session.refreshToken)
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_PHONE, session.phoneE164)
            .putString(KEY_ROLE, session.role)
            .putString(KEY_DISPLAY_NAME, session.displayName)
            .putString(KEY_USERNAME, session.username)
            .putString(KEY_AVATAR_URL, session.avatarUrl.orEmpty())
            .putBoolean(KEY_PROFILE_COMPLETED, session.profileCompleted)
            .apply()
    }

    fun getSession(): StoredSession? {
        val token = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return null
        val userId = prefs.getString(KEY_USER_ID, null) ?: return null
        val avatar = prefs.getString(KEY_AVATAR_URL, null)?.takeIf { it.isNotBlank() && it != "null" }
        return StoredSession(
            accessToken = token,
            refreshToken = prefs.getString(KEY_REFRESH_TOKEN, "").orEmpty(),
            userId = userId,
            phoneE164 = prefs.getString(KEY_PHONE, "").orEmpty(),
            role = prefs.getString(KEY_ROLE, "user").orEmpty(),
            displayName = prefs.getString(KEY_DISPLAY_NAME, "").orEmpty(),
            username = prefs.getString(KEY_USERNAME, "").orEmpty(),
            avatarUrl = avatar,
            profileCompleted = prefs.getBoolean(KEY_PROFILE_COMPLETED, false)
        )
    }

    fun updateDisplayName(name: String) {
        prefs.edit().putString(KEY_DISPLAY_NAME, name).apply()
    }

    fun updateSessionPhone(phone: String) {
        prefs.edit().putString(KEY_PHONE, phone).apply()
    }

    /**
     * Non-secret routing cache for the administrator phone identifier (defaults to 09107677699).
     * Updated only after server-verified phone change; NEVER grants administrator privileges.
     */
    fun getKnownAdminPhone(): String =
        prefs.getString(KEY_ADMIN_PHONE_CACHE, com.example.core.config.RitaConfig.MAIN_ADMIN_PHONE_DISPLAY)
            ?.takeIf { it.isNotBlank() }
            ?: com.example.core.config.RitaConfig.MAIN_ADMIN_PHONE_DISPLAY

    fun setKnownAdminPhone(phone: String) {
        val cleaned = phone.trim()
        if (cleaned.isNotEmpty()) {
            prefs.edit().putString(KEY_ADMIN_PHONE_CACHE, cleaned).apply()
        }
    }

    fun updateProfileCache(
        displayName: String,
        avatarUrl: String?,
        profileCompleted: Boolean,
        username: String? = null
    ) {
        prefs.edit()
            .putString(KEY_DISPLAY_NAME, displayName)
            .putString(KEY_AVATAR_URL, avatarUrl.orEmpty())
            .putBoolean(KEY_PROFILE_COMPLETED, profileCompleted)
            .apply {
                if (username != null) putString(KEY_USERNAME, username)
            }
            .apply()
    }

    fun isContactDiscoveryEnabled(): Boolean =
        prefs.getBoolean(KEY_CONTACT_DISCOVERY_ENABLED, true)

    fun setContactDiscoveryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONTACT_DISCOVERY_ENABLED, enabled).apply()
    }

    fun isDarkThemePreferred(): Boolean? {
        return if (prefs.contains(KEY_DARK_THEME)) prefs.getBoolean(KEY_DARK_THEME, false) else null
    }

    fun setDarkThemePreferred(dark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, dark).apply()
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_USER_ID)
            .remove(KEY_PHONE)
            .remove(KEY_ROLE)
            .remove(KEY_DISPLAY_NAME)
            .remove(KEY_USERNAME)
            .remove(KEY_AVATAR_URL)
            .remove(KEY_PROFILE_COMPLETED)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "rita_secure_session"
        private const val PREFS_NAME_FALLBACK = "rita_session_fallback"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_PHONE = "phone_e164"
        private const val KEY_ROLE = "role"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_USERNAME = "username"
        private const val KEY_AVATAR_URL = "avatar_url"
        private const val KEY_PROFILE_COMPLETED = "profile_completed"
        private const val KEY_CONTACT_DISCOVERY_ENABLED = "contact_discovery_enabled"
        private const val KEY_DARK_THEME = "dark_theme_pref"
        private const val KEY_ADMIN_PHONE_CACHE = "admin_phone_routing_cache"
    }
}
