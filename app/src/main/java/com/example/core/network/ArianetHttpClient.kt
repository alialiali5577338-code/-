package com.example.core.network

import com.example.core.config.RitaConfig
import com.example.core.security.EncryptedSessionStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(
        val messageFa: String,
        val code: Int? = null,
        val isNotConfigured: Boolean = false,
        val errorCode: String? = null
    ) : ApiResult<Nothing>()
}

/**
 * Real HTTP client communicating directly with the existing Arianet BaaS project:
 * https://anheubxyoe0y14u5je9j.baas.arianet.app
 *
 * Uses ONLY the public publishable key (`apikey`) and user JWT (`Authorization: Bearer`).
 * Never logs passwords, OTP codes, or tokens.
 */
class ArianetHttpClient(
    private val sessionStore: EncryptedSessionStore
) {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildRequest(
        path: String,
        method: String,
        bodyJson: String? = null,
        useUserToken: Boolean = true,
        preferHeader: String? = null
    ): Request {
        val url = if (path.startsWith("http")) path else "${RitaConfig.arianetUrl}$path"
        val builder = Request.Builder()
            .url(url)
            .addHeader("apikey", RitaConfig.publishableKey)
            .addHeader("Accept", "application/json")

        val token = if (useUserToken) sessionStore.getSession()?.accessToken else null
        if (!token.isNullOrBlank()) {
            builder.addHeader("Authorization", "Bearer $token")
        }
        if (preferHeader != null) {
            builder.addHeader("Prefer", preferHeader)
        }

        when (method.uppercase()) {
            "GET" -> builder.get()
            "POST" -> builder.post((bodyJson ?: "{}").toRequestBody(jsonMediaType))
            "PUT" -> builder.put((bodyJson ?: "{}").toRequestBody(jsonMediaType))
            "PATCH" -> builder.patch((bodyJson ?: "{}").toRequestBody(jsonMediaType))
            "DELETE" -> if (bodyJson != null) builder.delete(bodyJson.toRequestBody(jsonMediaType)) else builder.delete()
        }
        return builder.build()
    }

    suspend fun postJson(
        path: String,
        payload: JSONObject,
        useUserToken: Boolean = true,
        preferHeader: String? = null
    ): ApiResult<String> = executeRequest(
        buildRequest(path, "POST", payload.toString(), useUserToken, preferHeader)
    )

    suspend fun putJson(
        path: String,
        payload: JSONObject,
        useUserToken: Boolean = true
    ): ApiResult<String> = executeRequest(
        buildRequest(path, "PUT", payload.toString(), useUserToken)
    )

    suspend fun getJson(
        path: String,
        useUserToken: Boolean = true
    ): ApiResult<String> = executeRequest(
        buildRequest(path, "GET", null, useUserToken)
    )

    suspend fun postJsonWithToken(
        path: String,
        payload: JSONObject,
        bearerToken: String
    ): ApiResult<String> {
        val url = if (path.startsWith("http")) path else "${RitaConfig.arianetUrl}$path"
        val req = Request.Builder()
            .url(url)
            .addHeader("apikey", RitaConfig.publishableKey)
            .addHeader("Accept", "application/json")
            .addHeader("Authorization", "Bearer $bearerToken")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        return executeRequest(req)
    }

    suspend fun getJsonWithToken(
        path: String,
        bearerToken: String
    ): ApiResult<String> {
        val url = if (path.startsWith("http")) path else "${RitaConfig.arianetUrl}$path"
        val req = Request.Builder()
            .url(url)
            .addHeader("apikey", RitaConfig.publishableKey)
            .addHeader("Accept", "application/json")
            .addHeader("Authorization", "Bearer $bearerToken")
            .get()
            .build()
        return executeRequest(req)
    }

    suspend fun patchJson(
        path: String,
        payload: JSONObject,
        useUserToken: Boolean = true,
        preferHeader: String? = "return=representation"
    ): ApiResult<String> = executeRequest(
        buildRequest(path, "PATCH", payload.toString(), useUserToken, preferHeader)
    )

    suspend fun deleteJson(
        path: String,
        useUserToken: Boolean = true
    ): ApiResult<String> = executeRequest(
        buildRequest(path, "DELETE", null, useUserToken)
    )

    suspend fun uploadBinary(
        storagePath: String,
        bytes: ByteArray,
        contentType: String = "image/jpeg"
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        val url = "${RitaConfig.arianetUrl}/storage/v1/object/$storagePath"
        val token = sessionStore.getSession()?.accessToken
        val reqBuilder = Request.Builder()
            .url(url)
            .addHeader("apikey", RitaConfig.publishableKey)
            .addHeader("x-upsert", "true")
            .post(bytes.toRequestBody(contentType.toMediaType()))
        if (!token.isNullOrBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $token")
        }
        executeRequest(reqBuilder.build())
    }

    suspend fun checkHealth(): ApiResult<String> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${RitaConfig.arianetUrl}/auth/v1/health")
            .addHeader("apikey", RitaConfig.publishableKey)
            .get()
            .build()
        executeRequest(req)
    }

    private suspend fun executeRequest(request: Request): ApiResult<String> = withContext(Dispatchers.IO) {
        try {
            okHttp.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    ApiResult.Success(raw)
                } else {
                    val parsedErr = extractServerError(raw)
                    val isNotConfig = response.code in listOf(404, 501, 502, 503)
                    ApiResult.Error(
                        messageFa = mapFriendlyError(response.code, parsedErr.first, parsedErr.second)
                            ?: parsedErr.second
                            ?: mapHttpError(response.code),
                        code = response.code,
                        isNotConfigured = isNotConfig,
                        errorCode = parsedErr.first
                    )
                }
            }
        } catch (_: IOException) {
            ApiResult.Error(
                messageFa = "اتصال به سرور ریتا (Arianet) برقرار نشد. اینترنت خود را بررسی کنید.",
                code = null
            )
        } catch (e: Exception) {
            ApiResult.Error(
                messageFa = "خطای غیرمنتظره در ارتباط با سرور: ${e.localizedMessage ?: "نامشخص"}",
                code = null
            )
        }
    }

    private fun extractServerError(raw: String): Pair<String?, String?> {
        if (raw.isBlank()) return null to null
        return try {
            val trimmed = raw.trim()
            if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                val code = listOf("error_code", "code")
                    .firstNotNullOfOrNull { key ->
                        obj.optString(key).takeIf { it.isNotBlank() && it != "null" }
                    }
                val message = listOf("msg", "message", "error_description", "error")
                    .firstNotNullOfOrNull { key ->
                        obj.optString(key).takeIf { it.isNotBlank() && it != "null" }
                    }
                code to message
            } else {
                null to null
            }
        } catch (_: Exception) {
            null to null
        }
    }

    private fun mapFriendlyError(httpCode: Int, errorCode: String?, rawMsg: String?): String? {
        val codeLower = errorCode?.lowercase().orEmpty()
        val msgLower = rawMsg?.lowercase().orEmpty()
        return when {
            codeLower == "otp_expired" || msgLower.contains("token has expired") || msgLower.contains("otp expired") ->
                "کد تأیید منقضی شده یا نامعتبر است. لطفاً کد جدید دریافت کنید."
            codeLower == "invalid_credentials" || msgLower.contains("invalid otp") || msgLower.contains("token is invalid") ->
                "کد تأیید واردشده نادرست است."
            codeLower == "over_sms_send_rate_limit" || codeLower == "over_request_rate_limit" || httpCode == 429 ->
                "تعداد درخواست‌های پیامک بیش از حد مجاز است. لطفاً کمی بعد دوباره تلاش کنید."
            codeLower == "sms_send_failed" ->
                "ارسال پیامک از طریق سرویس‌دهنده Arianet ناموفق بود. لطفاً شماره و تنظیمات پیامک سرور را بررسی کنید."
            codeLower == "phone_provider_disabled" ->
                "احراز هویت با شماره تلفن در تنظیمات Arianet غیرفعال است."
            codeLower == "pgrst205" ->
                "جدول مورد نظر هنوز در پایگاه‌داده Arianet ایجاد نشده است."
            codeLower == "pgrst204" ->
                "ستون مورد نظر در جدول پایگاه‌داده Arianet وجود ندارد."
            codeLower == "23505" || msgLower.contains("duplicate key") || msgLower.contains("unique constraint") ->
                "این نام کاربری قبلاً ثبت شده است. لطفاً نام کاربری دیگری انتخاب کنید."
            codeLower == "42501" || msgLower.contains("row-level security") || msgLower.contains("permission denied") ->
                "دسترسی پایگاه‌داده (RLS) برای این عملیات مجاز نیست. لطفاً مجوزهای جدول user_profiles را بررسی کنید."
            msgLower.contains("bucket not found") || codeLower == "bucket_not_found" ->
                "فضای ذخیره‌سازی تصاویر (bucket: avatars) هنوز روی سرور Arianet ایجاد نشده است."
            codeLower == "refresh_token_not_found" || codeLower == "invalid_grant" || msgLower.contains("refresh token") ->
                "نشست کاربری شما منقضی شده است. لطفاً دوباره وارد شوید."
            else -> null
        }
    }

    private fun mapHttpError(code: Int): String = when (code) {
        400 -> "اطلاعات ارسالی نامعتبر است."
        401 -> "نشست کاربری شما معتبر نیست یا منقضی شده است."
        403 -> "شما مجوز انجام این عملیات را ندارید."
        404 -> "سرویس درخواستی هنوز روی سرور Arianet فعال نشده است."
        409 -> "این اطلاعات قبلاً ثبت شده است."
        429 -> "تعداد درخواست‌ها بیش از حد مجاز است. لطفاً کمی بعد دوباره تلاش کنید."
        502, 503 -> "سرویس سرور (مانند پیامک یا Edge Function) هنوز پیکربندی نشده است."
        else -> "خطای سرور (کد $code). لطفاً بعداً تلاش کنید."
    }

    fun parseJsonArrayOrEmpty(raw: String): JSONArray =
        try { JSONArray(raw.ifBlank { "[]" }) } catch (_: Exception) { JSONArray() }

    fun parseJsonObjectOrEmpty(raw: String): JSONObject =
        try { JSONObject(raw.ifBlank { "{}" }) } catch (_: Exception) { JSONObject() }
}
