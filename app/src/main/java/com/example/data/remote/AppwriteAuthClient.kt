package com.example.data.remote

import com.example.core.AppConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

data class AppwriteSession(val userId: String, val secret: String)

class AppwriteAuthClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun sessionCookie(secret: String): String {
        val projectId = AppConfig.appwriteProjectId
        return "a_session_${projectId}_legacy=$secret; a_session_${projectId}=$secret"
    }

    private fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        session: String? = null,
    ): JSONObject {
        check(AppConfig.isAppwriteConfigured) { "Appwrite endpoint or project ID is missing." }
        val builder = Request.Builder()
            .url("${AppConfig.appwriteEndpoint}/${path.trimStart('/')}")
            .header("X-Appwrite-Project", AppConfig.appwriteProjectId)
            .header("Accept", "application/json")

        if (!session.isNullOrBlank()) {
            builder.header("Cookie", sessionCookie(session))
        }

        val requestBody = body?.toString()
            ?.toRequestBody("application/json; charset=utf-8".toMediaType())

        when (method) {
            "POST" -> builder.post(
                requestBody ?: "{}".toRequestBody("application/json; charset=utf-8".toMediaType())
            )
            "PATCH" -> builder.patch(
                requestBody ?: "{}".toRequestBody("application/json; charset=utf-8".toMediaType())
            )
            "DELETE" -> builder.delete()
            "GET" -> builder.get()
            else -> throw IllegalArgumentException("Unsupported Appwrite request.")
        }

        http.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching { JSONObject(raw).optString("message") }
                    .getOrNull().orEmpty()
                throw IOException(
                    message.ifBlank { "Appwrite request failed (HTTP ${response.code})." }
                )
            }
            return if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }

    fun createAccount(email: String, password: String, name: String): JSONObject =
        request(
            "POST",
            "/account",
            JSONObject()
                .put("userId", UUID.randomUUID().toString())
                .put("email", email)
                .put("password", password)
                .put("name", name),
        )

    fun createSession(email: String, password: String): AppwriteSession {
        check(AppConfig.isAppwriteConfigured) { "Appwrite endpoint or project ID is missing." }

        val body = JSONObject()
            .put("email", email)
            .put("password", password)

        val request = Request.Builder()
            .url("${AppConfig.appwriteEndpoint}/account/sessions/email")
            .header("X-Appwrite-Project", AppConfig.appwriteProjectId)
            .header("Accept", "application/json")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching { JSONObject(raw).optString("message") }
                    .getOrNull().orEmpty()
                throw IOException(
                    message.ifBlank { "Appwrite login failed (HTTP ${response.code})." }
                )
            }

            val json = if (raw.isBlank()) JSONObject() else JSONObject(raw)
            val userId = json.optString("userId").ifBlank {
                json.optJSONObject("user")?.optString("\$id").orEmpty()
            }

            val projectCookieName = "a_session_${AppConfig.appwriteProjectId}"
            val cookieValues = response.headers.values("Set-Cookie")
                .mapNotNull { header ->
                    val pair = header.substringBefore(';').trim()
                    val separator = pair.indexOf('=')
                    if (separator <= 0) null
                    else pair.substring(0, separator) to pair.substring(separator + 1)
                }
                .toMap()

            val cookieSecret = cookieValues[projectCookieName]
                ?: cookieValues["${projectCookieName}_legacy"]
                ?: ""

            val secret = json.optString("secret").ifBlank { cookieSecret }

            if (userId.isBlank() || secret.isBlank()) {
                throw IOException(
                    "Appwrite login succeeded but its session cookie was missing. " +
                        "Please retry. If this continues, check the Appwrite endpoint and project ID."
                )
            }

            return AppwriteSession(userId, secret)
        }
    }

    fun getAccount(session: String): JSONObject = request("GET", "/account", session = session)

    /** Creates a short-lived Appwrite JWT for authenticated Kora backend requests. */
    fun createJWT(session: String): String {
        val jwt = request("POST", "/account/jwts", JSONObject(), session).optString("jwt")
        if (jwt.isBlank()) throw IOException("Appwrite did not return a backend JWT.")
        return jwt
    }

    fun updatePrefs(session: String, prefs: JSONObject) {
        request("PATCH", "/account/prefs", JSONObject().put("prefs", prefs), session)
    }

    fun deleteCurrentSession(session: String) {
        request("DELETE", "/account/sessions/current", session = session)
    }

    fun recoverPassword(email: String, url: String) {
        request("POST", "/account/recovery", JSONObject().put("email", email).put("url", url))
    }

    fun createVerification(session: String, userId: String, email: String, url: String) {
        request(
            "POST",
            "/account/verification",
            JSONObject().put("userId", userId).put("email", email).put("url", url),
            session,
        )
    }
}
