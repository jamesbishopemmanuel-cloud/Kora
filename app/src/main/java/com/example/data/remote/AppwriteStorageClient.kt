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

    private fun sessionCookie(session: String): String {
        val projectId = AppConfig.appwriteProjectId
        return "a_session_${projectId}_legacy=$session; a_session_${projectId}=$session"
    }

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
        require(bucketId in setOf("avatars", "product-covers", "digital-assets")) { "Unsupported Kora storage category." }
        // Appwrite plan allows one bucket. Keep logical categories in Kora, but store every file in the existing shared bucket.
        val physicalBucketId = "avatars"
        require(session.isNotBlank() && ownerId.isNotBlank()) { "A valid Appwrite session is required." }
        require(bytes.isNotEmpty()) { "Cannot upload an empty file." }

        val permissions = if (publicRead) listOf("read(\"any\")") else listOf("read(\"user:$ownerId\")")
        val fileId = UUID.randomUUID().toString()
        val chunkSize = 5 * 1024 * 1024
        var offset = 0

        while (offset < bytes.size) {
            val endExclusive = minOf(offset + chunkSize, bytes.size)
            val chunk = bytes.copyOfRange(offset, endExclusive)
            val part = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .apply {
                    if (offset == 0) {
                        addFormDataPart("fileId", fileId)
                        permissions.forEach { addFormDataPart("permissions[]", it) }
                    }
                    addFormDataPart(
                        "file",
                        fileName,
                        chunk.toRequestBody(mimeType.toMediaTypeOrNull()),
                    )
                }
                .build()

            val requestBuilder = Request.Builder()
                .url("${AppConfig.appwriteEndpoint}/storage/buckets/$physicalBucketId/files")
                .header("X-Appwrite-Project", AppConfig.appwriteProjectId)
                .header("Cookie", sessionCookie(session))
                .header("X-Appwrite-Session", session)
                .header("Accept", "application/json")
                .header("Content-Range", "bytes $offset-${endExclusive - 1}/${bytes.size}")
                .post(part)

            if (offset > 0) requestBuilder.header("X-Appwrite-ID", fileId)

            http.newCall(requestBuilder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = runCatching { JSONObject(raw).optString("message") }.getOrNull().orEmpty()
                    throw IOException(message.ifBlank { "Appwrite Storage upload failed (HTTP ${response.code})." })
                }
            }
            offset = endExclusive
        }
        return fileId
    }
}
