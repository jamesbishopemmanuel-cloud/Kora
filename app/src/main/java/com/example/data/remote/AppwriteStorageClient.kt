package com.example.data.remote

import com.example.core.AppConfig
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Appwrite Storage client. It uses the signed-in user's Appwrite session only.
 * The privileged Appwrite API key is never included in the Android application.
 */
class AppwriteStorageClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()

    fun uploadFile(
        bucketId: String,
        fileName: String,
        bytes: ByteArray,
        mimeType: String,
        session: String,
        ownerId: String,
        publicRead: Boolean,
    ): String {
        check(AppConfig.isAppwriteConfigured) { "Appwrite Storage is not configured." }
        require(bucketId in setOf("avatars", "product-covers", "digital-assets")) { "Unsupported Kora storage bucket." }
        require(session.isNotBlank() && ownerId.isNotBlank()) { "A valid Appwrite session is required." }

        val permissions = if (publicRead) {
            listOf("read(\"any\")")
        } else {
            listOf("read(\"user:$ownerId\")")
        }
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("fileId", UUID.randomUUID().toString())
            .addFormDataPart("permissions[]", permissions.first())
            .addFormDataPart(
                "file",
                fileName,
                bytes.toRequestBody(mimeType.toMediaTypeOrNull()),
            )
            .build()

        val request = Request.Builder()
            .url("${AppConfig.appwriteEndpoint}/storage/buckets/$bucketId/files")
            .header("X-Appwrite-Project", AppConfig.appwriteProjectId)
            .header("X-Appwrite-Session", session)
            .header("Accept", "application/json")
            .post(multipart)
            .build()

        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching { JSONObject(raw).optString("message") }.getOrNull().orEmpty()
                throw IOException(message.ifBlank { "Appwrite Storage upload failed (HTTP ${response.code})." })
            }
            val json = JSONObject(raw)
            return json.optString("$"+"id").takeIf { it.isNotBlank() }
                ?: throw IOException("Appwrite Storage did not return a file ID.")
        }
    }
}
