package com.example.data.remote

import com.example.core.AppConfig
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class SupabaseSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val user: JSONObject,
)

class SupabaseAuthClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun call(
        method: String,
        path: String,
        body: JSONObject? = null,
        accessToken: String? = null,
    ): JSONObject {
        check(AppConfig.isSupabaseConfigured) {
            "Supabase is not configured. Add SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY to GitHub Actions secrets."
        }
        val url = (AppConfig.supabaseUrl + "/").toHttpUrl().newBuilder()
            .addPathSegments(path.trimStart('/'))
            .build()
        val builder = Request.Builder()
            .url(url)
            .header("apikey", AppConfig.supabasePublishableKey)
            .header("Accept", "application/json")
        if (!accessToken.isNullOrBlank()) builder.header("Authorization", "Bearer $accessToken")
        val requestBody = body?.toString()?.toRequestBody("application/json; charset=utf-8".toMediaType())
        when (method) {
            "POST" -> builder.post(requestBody ?: "{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
            "PUT" -> builder.put(requestBody ?: "{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
            else -> throw IllegalArgumentException("Unsupported Supabase request.")
        }
        http.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val json = runCatching { JSONObject(raw) }.getOrNull()
                val message = json?.optString("msg")?.takeIf { it.isNotBlank() }
                    ?: json?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: json?.optString("error_description")?.takeIf { it.isNotBlank() }
                    ?: json?.optString("error")?.takeIf { it.isNotBlank() }
                throw IOException(message ?: "Supabase request failed (HTTP ${response.code}).")
            }
            return if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }

    private fun session(json: JSONObject): SupabaseSession {
        val user = json.optJSONObject("user") ?: json
        val access = json.optString("access_token")
        val refresh = json.optString("refresh_token")
        val id = user.optString("id")
        val email = user.optString("email")
        if (access.isBlank() || id.isBlank()) {
            throw IOException("Supabase did not return an active session. Check your email if confirmation is enabled.")
        }
        return SupabaseSession(access, refresh, id, email, user)
    }

    fun signUp(email: String, password: String, metadata: JSONObject): SupabaseSession? {
        val json = call(
            "POST", "auth/v1/signup",
            JSONObject().put("email", email).put("password", password).put("data", metadata),
        )
        return if (json.optString("access_token").isNotBlank()) session(json) else null
    }

    fun signIn(email: String, password: String): SupabaseSession =
        session(call("POST", "auth/v1/token?grant_type=password",
            JSONObject().put("email", email).put("password", password)))

    fun refresh(refreshToken: String): SupabaseSession =
        session(call("POST", "auth/v1/token?grant_type=refresh_token",
            JSONObject().put("refresh_token", refreshToken)))

    fun getUser(accessToken: String): JSONObject =
        call("GET", "auth/v1/user", accessToken = accessToken)

    fun updateMetadata(accessToken: String, metadata: JSONObject): JSONObject =
        call("PUT", "auth/v1/user", JSONObject().put("data", metadata), accessToken)

    fun recoverPassword(email: String) {
        val url = (AppConfig.supabaseUrl + "/").toHttpUrl().newBuilder()
            .addPathSegments("auth/v1/recover")
        if (AppConfig.supabaseRedirectUrl.isNotBlank()) {
            url.addQueryParameter("redirect_to", AppConfig.supabaseRedirectUrl)
        }
        call("POST", url.build().encodedPath.removePrefix("/") +
            (url.build().encodedQuery?.let { "?$it" } ?: ""), JSONObject().put("email", email))
    }

    fun resendVerification(email: String) {
        call("POST", "auth/v1/resend", JSONObject().put("type", "signup").put("email", email))
    }

    fun signOut(accessToken: String) {
        call("POST", "auth/v1/logout", JSONObject(), accessToken)
    }
}
