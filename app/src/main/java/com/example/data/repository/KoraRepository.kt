package com.example.data.repository

import android.content.ContentResolver
import android.net.Uri
import com.example.core.AppConfig
import com.example.data.local.SessionStorage
import com.example.data.local.StoredSession
import com.example.data.model.*
import com.example.data.remote.KoraApiClientProvider
import com.example.data.remote.SupabaseAuthClient
import com.example.data.remote.SupabaseStorageClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import retrofit2.HttpException
import java.util.UUID

class KoraRepository(
    private val client: KoraApiClientProvider,
    private val sessionStorage: SessionStorage,
    private val supabaseAuth: SupabaseAuthClient,
    private val supabaseStorage: SupabaseStorageClient,
) {
    val sessionFlow: Flow<StoredSession> = sessionStorage.sessionFlow

    private suspend fun <T> safeCall(block: suspend () -> T): Result<T> = withContext(Dispatchers.IO) {
        if (!AppConfig.isBackendConfigured) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Supabase API is not configured. Check SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY or SUPABASE_ANON_KEY, then rebuild Kavora."
                )
            )
        }
        try {
            Result.success(block())
        } catch (e: HttpException) {
            val raw = e.response()?.errorBody()?.string().orEmpty()
            val msg = parseBackendError(raw).ifBlank { "Request failed (${e.code()})" }
            Result.failure(IllegalStateException(msg))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Network error"))
        }
    }

    private fun parseBackendError(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            val json = JSONObject(raw)
            json.optString("msg").takeIf { it.isNotBlank() }
                ?: json.optString("error_description").takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
                ?: json.optString("error").takeIf { it.isNotBlank() }
                ?: raw
        } catch (_: Exception) {
            raw
        }
    }

    // --- Supabase Authentication ---

    suspend fun signUp(email: String, password: String, fullName: String, username: String, role: String, storeName: String?): Result<UserProfile?> = withContext(Dispatchers.IO) {
        runCatching {
            check(AppConfig.isSupabaseConfigured) { "Supabase is not configured. Check SUPABASE_URL and either SUPABASE_PUBLISHABLE_KEY or SUPABASE_ANON_KEY." }
            val cleanEmail = email.trim().lowercase()
            val handle = username.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "")
            require(handle.length >= 3) { "Choose a username with at least 3 characters." }
            require(role == "creator" || role == "customer") { "Choose a valid Kora account type." }
            val metadata = JSONObject()
                .put("full_name", fullName.trim())
                .put("username", handle)
                .put("role", role)
                .put("store_name", storeName?.trim().orEmpty())
            val session = supabaseAuth.signUp(cleanEmail, password, metadata) ?: return@runCatching null
            sessionStorage.saveSession(session.accessToken, session.refreshToken, session.userId, cleanEmail, "supabase")
            val profile = profileFromSupabase(session.user, session.userId, cleanEmail)
            // Supabase Auth is the source of truth. Profile-table availability must not
            // block account creation or leave a newly created user unable to sign in.
            runCatching {
                client.restApi.upsertProfile(ProfileUpsert(
                    profile.id, profile.email, profile.fullName, profile.username, profile.role,
                    profile.storeName, profile.storeDescription
                ))
            }
            profile
        }
    }

    suspend fun signIn(email: String, password: String): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            check(AppConfig.isSupabaseConfigured) { "Supabase is not configured. Check SUPABASE_URL and either SUPABASE_PUBLISHABLE_KEY or SUPABASE_ANON_KEY." }
            val cleanEmail = email.trim().lowercase()
            val session = supabaseAuth.signIn(cleanEmail, password)
            sessionStorage.saveSession(session.accessToken, session.refreshToken, session.userId, cleanEmail, "supabase")
            val user = supabaseAuth.getUser(session.accessToken)
            val fallback = profileFromSupabase(user, session.userId, cleanEmail)
            val storedProfile = runCatching {
                client.restApi.getProfiles(idFilter = "eq.${session.userId}").firstOrNull()
            }.getOrNull()
            if (storedProfile == null) {
                // Profile sync is best-effort: a Railway/Postgres 503 must not undo a
                // successful Supabase password sign-in.
                runCatching {
                    client.restApi.upsertProfile(ProfileUpsert(
                        fallback.id, fallback.email, fallback.fullName, fallback.username, fallback.role,
                        fallback.storeName, fallback.storeDescription
                    ))
                }
            }
            storedProfile ?: fallback
        }
    }

    private fun profileFromSupabase(user: JSONObject, userId: String, email: String): UserProfile {
        val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
        val name = metadata.optString("full_name").ifBlank {
            user.optString("email").substringBefore("@").ifBlank { email.substringBefore("@") }
        }
        val username = metadata.optString("username").ifBlank {
            email.substringBefore("@").lowercase().replace(Regex("[^a-z0-9_-]"), "").take(24).ifBlank { "user" }
        }
        val role = metadata.optString("role").takeIf { it == "creator" || it == "customer" } ?: "customer"
        val store = metadata.optString("store_name").ifBlank { if (role == "creator") "${name}'s Store" else "" }
        val description = metadata.optString("store_description")
            .ifBlank { if (role == "creator") "Digital products, guides, and memberships by $name." else "" }
        return UserProfile(
            id = userId, email = user.optString("email").ifBlank { email }, fullName = name,
            username = username, role = role, storeName = store.takeIf { it.isNotBlank() },
            storeDescription = description.takeIf { it.isNotBlank() },
        )
    }

    suspend fun updateSupabaseAccountProfile(
        fullName: String,
        storeName: String,
        storeDescription: String,
    ): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val current = sessionStorage.current()
            check(current.isLoggedIn && current.authProvider == "supabase") {
                "Sign in with Supabase before editing your profile."
            }
            val user = supabaseAuth.getUser(current.accessToken.orEmpty())
            val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
            metadata.put("full_name", fullName.trim())
            metadata.put("store_name", storeName.trim())
            metadata.put("store_description", storeDescription.trim())
            val updated = supabaseAuth.updateMetadata(current.accessToken.orEmpty(), metadata)
            profileFromSupabase(updated, current.userId.orEmpty(), current.email.orEmpty())
        }
    }

    suspend fun recoverPassword(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            check(AppConfig.isSupabaseConfigured) { "Supabase is not configured. Check SUPABASE_URL and either SUPABASE_PUBLISHABLE_KEY or SUPABASE_ANON_KEY." }
            supabaseAuth.recoverPassword(email.trim())
        }
    }

    suspend fun resendVerification(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            check(AppConfig.isSupabaseConfigured) { "Supabase is not configured. Check SUPABASE_URL and either SUPABASE_PUBLISHABLE_KEY or SUPABASE_ANON_KEY." }
            supabaseAuth.resendVerification(email.trim())
        }
    }

    suspend fun refreshSessionIfNeeded(): Result<UserProfile?> = withContext(Dispatchers.IO) {
        runCatching {
            val current = sessionStorage.current()
            if (!current.isLoggedIn) return@runCatching null
            if (current.authProvider != "supabase") {
                sessionStorage.clearSession()
                return@runCatching null
            }
            val user = try {
                supabaseAuth.getUser(current.accessToken.orEmpty())
            } catch (expired: Exception) {
                val refreshToken = current.refreshToken.orEmpty()
                if (refreshToken.isBlank()) throw expired
                val refreshed = supabaseAuth.refresh(refreshToken)
                sessionStorage.saveSession(
                    refreshed.accessToken, refreshed.refreshToken, refreshed.userId,
                    refreshed.email.ifBlank { current.email.orEmpty() }, "supabase"
                )
                refreshed.user
            }
            val fallback = profileFromSupabase(user, current.userId.orEmpty(), current.email.orEmpty())
            val storedProfile = runCatching {
                client.restApi.getProfiles(idFilter = "eq.${current.userId}").firstOrNull()
            }.getOrNull()
            if (storedProfile == null) {
                // Do not discard a valid Supabase session just because the app database
                // is temporarily unavailable.
                runCatching {
                    client.restApi.upsertProfile(ProfileUpsert(
                        fallback.id, fallback.email, fallback.fullName, fallback.username, fallback.role,
                        fallback.storeName, fallback.storeDescription
                    ))
                }
            }
            storedProfile ?: fallback
        }
    }

    private suspend fun ensureFreshSupabaseSession() {
        val profile = refreshSessionIfNeeded().getOrElse { error ->
            throw IllegalStateException("Unable to verify your Supabase session. Check your connection and sign in again if needed. ${error.message.orEmpty()}")
        }
        check(profile != null) { "Your Supabase session has expired. Please sign in again." }
    }

    suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val current = sessionStorage.current()
            if (current.authProvider == "supabase" && !current.accessToken.isNullOrBlank()) {
                runCatching { supabaseAuth.signOut(current.accessToken) }
            }
            sessionStorage.clearSession()
        }
    }

    // --- Profiles & Storefronts ---

    suspend fun getMyProfile(userId: String): Result<UserProfile?> = safeCall {
        client.restApi.getProfiles(idFilter = "eq.$userId").firstOrNull()
    }

    suspend fun getProfileByUsername(username: String): Result<UserProfile?> = safeCall {
        client.restApi.getProfiles(usernameFilter = "eq.${username.trim().lowercase()}").firstOrNull()
    }

    suspend fun getAllCreators(): Result<List<UserProfile>> = safeCall {
        client.restApi.getProfiles(roleFilter = "eq.creator")
    }

    suspend fun getAllProfiles(): Result<List<UserProfile>> = safeCall {
        client.restApi.getProfiles()
    }

    suspend fun updateProfile(userId: String, update: ProfileUpdate): Result<UserProfile> = safeCall {
        client.restApi.updateProfile(idFilter = "eq.$userId", update = update).first()
    }

    // --- Supabase Storage Uploads ---

    suspend fun uploadUriToBucket(
        contentResolver: ContentResolver,
        uri: Uri,
        bucket: String,
        objectPath: String,
        mimeType: String,
    ): Result<String> = safeCall {
        ensureFreshSupabaseSession()
        check(AppConfig.isSupabaseConfigured) { "Supabase Storage is not configured. Check SUPABASE_URL and either SUPABASE_PUBLISHABLE_KEY or SUPABASE_ANON_KEY." }
        val active = sessionStorage.current()
        if (!active.isLoggedIn || active.authProvider != "supabase" ||
            active.userId.isNullOrBlank() || active.accessToken.isNullOrBlank()
        ) {
            throw IllegalStateException("Sign in to Kora before uploading files.")
        }
        val allowedBuckets = setOf("avatars", "product-covers", "digital-assets")
        if (bucket !in allowedBuckets) throw IllegalArgumentException("Unsupported Kora storage bucket.")

        val normalizedPath = objectPath.trim().trimStart('/')
        val ownerPrefix = "${active.userId}/"
        if (normalizedPath.isBlank() || normalizedPath.startsWith("../") ||
            normalizedPath.contains("/../") || !normalizedPath.startsWith(ownerPrefix)
        ) {
            throw IllegalArgumentException("Files can only be uploaded inside your own Kora storage folder.")
        }

        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Unable to read selected file.")
        if (bytes.isEmpty()) throw IllegalStateException("The selected file is empty.")

        supabaseStorage.uploadFile(
            bucket = bucket,
            objectPath = normalizedPath,
            bytes = bytes,
            mimeType = mimeType,
            accessToken = active.accessToken,
        )
    }

    // Demo/sample listings are never shown as real marketplace inventory.
    private fun Product.isDemoListing(): Boolean {
        val text = "$title $description $slug".lowercase()
        val markers = listOf(
            "demo product", "sample product", "test product", "example product",
            "placeholder product", "[demo]", "[sample]", "[test]", "dummy listing",
        )
        return markers.any(text::contains)
    }

    // --- Products ---

    suspend fun getPublishedProducts(): Result<List<Product>> = safeCall {
        client.restApi.getProducts(statusFilter = "eq.published").filterNot { it.isDemoListing() }
    }

    suspend fun getCreatorProducts(creatorId: String): Result<List<Product>> = safeCall {
        client.restApi.getProducts(creatorFilter = "eq.$creatorId").filterNot { it.isDemoListing() }
    }

    suspend fun getAllProductsAdmin(): Result<List<Product>> = safeCall {
        client.restApi.getProducts().filterNot { it.isDemoListing() }
    }

    suspend fun getProductById(productId: String): Result<Product?> = safeCall {
        client.restApi.getProducts(idFilter = "eq.$productId").firstOrNull()?.takeUnless { it.isDemoListing() }
    }

    suspend fun createProduct(payload: ProductDraftPayload): Result<Product> = safeCall {
        ensureFreshSupabaseSession()
        client.restApi.createProduct(payload).first()
    }

    suspend fun updateProduct(productId: String, fields: Map<String, Any?>): Result<Product> = safeCall {
        ensureFreshSupabaseSession()
        client.restApi.updateProduct(idFilter = "eq.$productId", fields = fields).first()
    }

    suspend fun deleteProduct(productId: String): Result<Unit> = safeCall {
        val res = client.restApi.deleteProduct("eq.$productId")
        if (!res.isSuccessful) throw IllegalStateException("Failed to delete product (${res.code()}).")
    }

    // --- Courses, Lessons & Learning ---

    suspend fun getCourseModules(productId: String): Result<List<CourseModule>> = safeCall {
        client.restApi.getCourseModules("eq.$productId")
    }

    suspend fun createCourseModule(productId: String, title: String, sortOrder: Int): Result<CourseModule> = safeCall {
        client.restApi.createCourseModule(CourseModuleInsert(productId, title, sortOrder)).first()
    }

    suspend fun getCourseLessons(moduleId: String): Result<List<CourseLesson>> = safeCall {
        client.restApi.getCourseLessons("eq.$moduleId")
    }

    suspend fun createCourseLesson(insert: CourseLessonInsert): Result<CourseLesson> = safeCall {
        client.restApi.createCourseLesson(insert).first()
    }

    suspend fun getEnrollments(userId: String): Result<List<Enrollment>> = safeCall {
        client.restApi.getEnrollments(userIdFilter = "eq.$userId")
    }

    suspend fun getLessonProgress(userId: String): Result<List<LessonProgress>> = safeCall {
        client.restApi.getLessonProgress("eq.$userId")
    }

    suspend fun setLessonCompleted(userId: String, lessonId: String, completed: Boolean): Result<LessonProgress> = safeCall {
        client.restApi.upsertLessonProgress(LessonProgressUpsert(userId, lessonId, completed)).first()
    }

    suspend fun issueCourseCertificate(enrollmentId: String): Result<Enrollment> = safeCall {
        val certCode = "KORA-CERT-${UUID.randomUUID().toString().take(8).uppercase()}"
        client.restApi.updateEnrollment(
            idFilter = "eq.$enrollmentId",
            fields = mapOf(
                "certificate_code" to certCode,
                "completed_at" to java.time.Instant.now().toString(),
            ),
        ).first()
    }

    suspend fun getUserSubscriptions(userId: String): Result<List<SubscriptionRecord>> = safeCall {
        client.restApi.getSubscriptions(userIdFilter = "eq.$userId")
    }

    suspend fun cancelSubscription(subscriptionId: String): Result<SubscriptionRecord> = safeCall {
        client.restApi.updateSubscription(
            idFilter = "eq.$subscriptionId",
            fields = mapOf("status" to "cancelled"),
        ).first()
    }

    // --- Checkout, Payments, Orders & Digital Delivery ---

    suspend fun validateCoupon(creatorId: String, code: String): Result<Coupon?> = safeCall {
        client.restApi.getCoupons(
            creatorIdFilter = "eq.$creatorId",
            codeFilter = "eq.${code.trim().uppercase()}",
            activeFilter = "eq.true",
        ).firstOrNull()
    }

    suspend fun initPayment(request: InitPaymentRequest): Result<InitPaymentResponse> = safeCall {
        val resp = client.functionsApi.initPayment(request)
        if (!resp.error.isNullOrBlank()) throw IllegalStateException(resp.error)
        resp
    }

    suspend fun verifyPayment(reference: String): Result<VerifyPaymentResponse> = safeCall {
        val resp = client.functionsApi.verifyPayment(VerifyPaymentRequest(reference))
        if (!resp.error.isNullOrBlank()) throw IllegalStateException(resp.error)
        resp
    }

    suspend fun getSignedDownloadUrl(productId: String): Result<DownloadUrlResponse> = safeCall {
        val session = sessionStorage.current()
        check(session.authProvider == "supabase" && !session.accessToken.isNullOrBlank()) { "Sign in with your Kora account before downloading." }
        val resp = client.functionsApi.getDownloadUrl(DownloadUrlRequest(productId))
        if (!resp.error.isNullOrBlank()) throw IllegalStateException(resp.error)
        resp
    }

    suspend fun logAbandonedCart(
        creatorId: String,
        productId: String,
        buyerEmail: String,
        amount: Double,
        currency: String,
    ): Result<Unit> = safeCall {
        client.restApi.logAbandonedCart(
            AbandonedCartInsert(creatorId, productId, buyerEmail, amount, currency)
        )
    }

    suspend fun getBuyerOrders(buyerId: String): Result<List<OrderRecord>> = safeCall {
        client.restApi.getOrders(buyerIdFilter = "eq.$buyerId")
    }

    suspend fun getCreatorOrders(creatorId: String): Result<List<OrderRecord>> = safeCall {
        client.restApi.getOrders(creatorIdFilter = "eq.$creatorId")
    }

    suspend fun getAllOrdersAdmin(): Result<List<OrderRecord>> = safeCall {
        client.restApi.getOrders()
    }

    suspend fun getCreatorTransactions(creatorId: String): Result<List<TransactionRecord>> = safeCall {
        client.restApi.getTransactions(creatorIdFilter = "eq.$creatorId")
    }

    suspend fun getAllTransactionsAdmin(): Result<List<TransactionRecord>> = safeCall {
        client.restApi.getTransactions()
    }

    // --- Reviews ---

    suspend fun getReviews(productId: String): Result<List<ReviewRecord>> = safeCall {
        client.restApi.getReviews("eq.$productId")
    }

    suspend fun postReview(review: ReviewInsert): Result<ReviewRecord> = safeCall {
        client.restApi.createReview(review).first()
    }

    // --- Affiliates & Payouts ---

    suspend fun getMyAffiliateProfile(userId: String): Result<AffiliateProfile?> = safeCall {
        client.restApi.getAffiliates(userIdFilter = "eq.$userId").firstOrNull()
    }

    suspend fun getAllAffiliatesAdmin(): Result<List<AffiliateProfile>> = safeCall {
        client.restApi.getAffiliates()
    }

    suspend fun registerAffiliate(
        userId: String,
        desiredCode: String,
        bank: String,
        account: String,
    ): Result<AffiliateProfile> = safeCall {
        val clean = desiredCode.trim().uppercase().replace(Regex("[^A-Z0-9_-]"), "")
        client.restApi.registerAffiliate(AffiliateInsert(userId, clean, bank.trim(), account.trim())).first()
    }

    suspend fun recordAffiliateClick(affiliateCode: String, productId: String): Result<Unit> = safeCall {
        sessionStorage.setPendingReferralCode(affiliateCode)
        client.restApi.recordAffiliateClick(AffiliateClickInsert(affiliateCode, productId))
    }

    suspend fun getAffiliateClicks(affiliateCode: String): Result<List<AffiliateClick>> = safeCall {
        client.restApi.getAffiliateClicks("eq.$affiliateCode")
    }

    suspend fun getAffiliateCommissions(affiliateId: String): Result<List<CommissionRecord>> = safeCall {
        client.restApi.getCommissions(affiliateIdFilter = "eq.$affiliateId")
    }

    suspend fun getAllCommissionsAdmin(): Result<List<CommissionRecord>> = safeCall {
        client.restApi.getCommissions()
    }

    suspend fun updateAffiliateStatus(affiliateId: String, status: String): Result<AffiliateProfile> = safeCall {
        client.restApi.updateAffiliate("eq.$affiliateId", mapOf("status" to status)).first()
    }

    suspend fun updateCommissionStatus(commissionId: String, status: String): Result<Unit> = safeCall {
        client.restApi.updateCommission("eq.$commissionId", mapOf("status" to status))
    }

    suspend fun getMyPayouts(userId: String): Result<List<PayoutRecord>> = safeCall {
        client.restApi.getPayouts(userIdFilter = "eq.$userId")
    }

    suspend fun getAllPayoutsAdmin(): Result<List<PayoutRecord>> = safeCall {
        client.restApi.getPayouts()
    }

    suspend fun requestPayout(insert: PayoutInsert): Result<PayoutRecord> = safeCall {
        client.restApi.createPayoutRequest(insert).first()
    }

    suspend fun updatePayoutStatus(payoutId: String, status: String): Result<Unit> = safeCall {
        client.restApi.updatePayout("eq.$payoutId", mapOf("status" to status))
    }

    // --- Marketing Tools & Notifications ---

    suspend fun getCreatorCoupons(creatorId: String): Result<List<Coupon>> = safeCall {
        client.restApi.getCoupons(creatorIdFilter = "eq.$creatorId")
    }

    suspend fun createCoupon(insert: CouponInsert): Result<Coupon> = safeCall {
        client.restApi.createCoupon(insert).first()
    }

    suspend fun toggleCoupon(couponId: String, isActive: Boolean): Result<Unit> = safeCall {
        client.restApi.updateCoupon("eq.$couponId", mapOf("is_active" to isActive))
    }

    suspend fun getAbandonedCarts(creatorId: String): Result<List<AbandonedCart>> = safeCall {
        client.restApi.getAbandonedCarts("eq.$creatorId")
    }

    suspend fun sendAbandonedCartReminder(cartId: String): Result<Unit> = safeCall {
        client.restApi.updateAbandonedCart("eq.$cartId", mapOf("reminder_sent" to true))
    }

    suspend fun getCampaigns(creatorId: String): Result<List<CampaignRecord>> = safeCall {
        client.restApi.getCampaigns("eq.$creatorId")
    }

    suspend fun createCampaign(insert: CampaignInsert): Result<CampaignRecord> = safeCall {
        client.restApi.createCampaign(insert).first()
    }

    suspend fun getNotifications(userId: String): Result<List<NotificationRecord>> = safeCall {
        client.restApi.getNotifications("eq.$userId")
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> = safeCall {
        client.restApi.markNotificationRead("eq.$notificationId", mapOf("is_read" to true))
    }

    // --- Refunds & Admin Settings ---

    suspend fun getRefundRequests(requesterId: String? = null): Result<List<RefundRequest>> = safeCall {
        client.restApi.getRefundRequests(requesterFilter = requesterId?.let { "eq.$it" })
    }

    suspend fun createRefundRequest(insert: RefundInsert): Result<RefundRequest> = safeCall {
        client.restApi.createRefundRequest(insert).first()
    }

    suspend fun updateRefundStatus(refundId: String, status: String): Result<Unit> = safeCall {
        client.restApi.updateRefundRequest("eq.$refundId", mapOf("status" to status))
    }

    suspend fun getPlatformSettings(): Result<PlatformSettings> = safeCall {
        client.restApi.getPlatformSettings().firstOrNull() ?: PlatformSettings()
    }

    suspend fun updatePlatformSettings(feePct: Double, paystackEnabled: Boolean, defaultCurrency: String): Result<PlatformSettings> = safeCall {
        client.restApi.updatePlatformSettings(
            fields = mapOf(
                "platform_fee_pct" to feePct,
                "paystack_enabled" to paystackEnabled,
                "default_currency" to defaultCurrency,
            )
        ).first()
    }
}
