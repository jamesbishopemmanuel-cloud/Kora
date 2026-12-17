package com.example.data.remote

import com.example.core.AppConfig
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class SupabaseStorageClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()

    fun uploadFile(
        bucket: String,
        objectPath: String,
        bytes: ByteArray,
        mimeType: String,
        accessToken: String,
    ): String {
        check(AppConfig.isSupabaseConfigured) { "Supabase Storage is not configured." }
        require(bucket in setOf("avatars", "product-covers", "digital-assets")) {
            "Unsupported Kora storage bucket."
        }
        require(bytes.isNotEmpty()) { "Cannot upload an empty file." }
        val encodedPath = objectPath.split('/').joinToString("/") {
            URLEncoder.encode(it, "UTF-8").replace("+", "%20")
        }
        val request = Request.Builder()
            .url("${AppConfig.supabaseUrl}/storage/v1/object/$bucket/$encodedPath")
            .header("apikey", AppConfig.supabasePublishableKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Content-Type", mimeType.ifBlank { "application/octet-stream" })
            .header("x-upsert", "true")
            .post(bytes.toRequestBody(mimeType.toMediaTypeOrNull()))
            .build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching { JSONObject(raw).optString("message") }.getOrNull().orEmpty()
                throw IOException(message.ifBlank { "Supabase Storage upload failed (HTTP ${response.code})." })
            }
        }
        return if (bucket == "digital-assets") {
            "supabase://$bucket/$objectPath"
        } else {
            "${AppConfig.supabaseUrl}/storage/v1/object/public/$bucket/$encodedPath"
        }
    }
}
