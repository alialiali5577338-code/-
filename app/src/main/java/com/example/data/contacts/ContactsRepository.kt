package com.example.data.contacts

import android.content.Context
import android.provider.ContactsContract
import com.example.core.config.RitaConfig
import com.example.core.network.ApiResult
import com.example.core.network.ArianetHttpClient
import com.example.core.phone.PhoneNormalizer
import com.example.data.model.DiscoveredContact
import com.example.data.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Privacy-preserving contact discovery repository.
 * - Reads device contacts ONLY when explicitly triggered by the user after granting READ_CONTACTS.
 * - Normalizes numbers to E.164 and hashes them with SHA-256 locally BEFORE sending.
 * - NEVER uploads raw phone address books or lists unrelated registered users.
 */
class ContactsRepository(
    private val context: Context,
    private val http: ArianetHttpClient
) {
    suspend fun syncMatchedContacts(defaultRegionIso: String = "AF"): ApiResult<List<DiscoveredContact>> {
        val localMap = readLocalContactHashes(defaultRegionIso)
        if (localMap.isEmpty()) return ApiResult.Success(emptyList())

        val hashes = localMap.keys.take(500)
        val payload = JSONObject().put("phone_hashes", JSONArray(hashes))

        return when (val res = http.postJson(RitaConfig.FN_CONTACT_MATCH, payload)) {
            is ApiResult.Success -> {
                val arr = http.parseJsonObjectOrEmpty(res.data).optJSONArray("matches")
                val list = mutableListOf<DiscoveredContact>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val hash = o.optString("phone_hash")
                        list.add(
                            DiscoveredContact(
                                userId = o.optString("user_id"),
                                phoneHash = hash,
                                localContactName = localMap[hash] ?: o.optString("display_name"),
                                displayName = o.optString("display_name", "کاربر ریتا"),
                                bio = o.optString("bio"),
                                avatarUrl = o.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" },
                                isOnline = o.optBoolean("is_online", false),
                                lastSeenAt = o.optString("last_seen_at").takeIf { it.isNotBlank() && it != "null" }
                            )
                        )
                    }
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> ApiResult.Error(
                messageFa = if (res.code == 404) {
                    "تابع contact-match روی سرور Arianet هنوز مستقر نشده است."
                } else res.messageFa,
                code = res.code,
                isNotConfigured = res.isNotConfigured
            )
        }
    }

    suspend fun searchByExactPhone(phoneE164: String): ApiResult<UserProfile?> {
        val payload = JSONObject().put("phone_e164", phoneE164)
        return when (val res = http.postJson(RitaConfig.FN_EXACT_SEARCH, payload)) {
            is ApiResult.Success -> {
                val o = http.parseJsonObjectOrEmpty(res.data).optJSONObject("result")
                    ?: return ApiResult.Success(null)
                ApiResult.Success(
                    UserProfile(
                        userId = o.optString("user_id"),
                        displayName = o.optString("display_name", "کاربر ریتا"),
                        bio = o.optString("bio"),
                        avatarUrl = o.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" },
                        isOnline = o.optBoolean("is_online", false),
                        lastSeenAt = o.optString("last_seen_at").takeIf { it.isNotBlank() && it != "null" }
                    )
                )
            }
            is ApiResult.Error -> res
        }
    }

    private suspend fun readLocalContactHashes(defaultRegionIso: String): Map<String, String> =
        withContext(Dispatchers.IO) {
            val map = linkedMapOf<String, String>()
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            try {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (cursor.moveToNext()) {
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                        val rawNum = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                        val e164 = PhoneNormalizer.normalizeToE164(rawNum, defaultRegionIso) ?: continue
                        val hash = PhoneNormalizer.sha256Hex(e164)
                        map.putIfAbsent(hash, name)
                    }
                }
            } catch (_: SecurityException) {
                return@withContext emptyMap()
            }
            map
        }
}
