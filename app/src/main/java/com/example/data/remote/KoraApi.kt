package com.example.data.remote

import com.example.core.AppConfig
import com.example.data.local.SessionStorage
import com.example.data.model.*
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

interface KoraRestApi {
    // Profiles
    @GET("rest/v1/profiles")
    suspend fun getProfiles(
        @Query("id") idFilter: String? = null,
        @Query("username") usernameFilter: String? = null,
        @Query("role") roleFilter: String? = null,
        @Query("order") order: String = "created_at.desc",
    ): List<UserProfile>

    @Headers("Prefer: return=representation,resolution=merge-duplicates")
    @POST("rest/v1/profiles")
    suspend fun upsertProfile(@Body profile: ProfileUpsert): List<UserProfile>

    @Headers("Prefer: return=representation")
    @PATCH("rest/v1/profiles")
    suspend fun updateProfile(
        @Query("id") idFilter: String,
        @Body update: ProfileUpdate,
    ): List<UserProfile>

    // Products
    @GET("rest/v1/products")
    suspend fun getProducts(
        @Query("id") idFilter: String? = null,
        @Query("creator_id") creatorFilter: String? = null,
        @Query("status") statusFilter: String? = null,
        @Query("category") categoryFilter: String? = null,
        @Query("order") order: String = "created_at.desc",
    ): List<Product>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/products")
    suspend fun createProduct(@Body product: ProductDraftPayload): List<Product>

    @Headers("Prefer: return=representation")
    @PATCH("rest/v1/products")
    suspend fun updateProduct(
        @Query("id") idFilter: String,
        @Body fields: Map<String, @JvmSuppressWildcards Any?>,
    ): List<Product>

    @DELETE("rest/v1/products")
    suspend fun deleteProduct(@Query("id") idFilter: String): retrofit2.Response<Unit>

    // Course modules & lessons
    @GET("rest/v1/course_modules")
    suspend fun getCourseModules(
        @Query("product_id") productIdFilter: String,
        @Query("order") order: String = "sort_order.asc",
    ): List<CourseModule>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/course_modules")
    suspend fun createCourseModule(@Body module: CourseModuleInsert): List<CourseModule>

    @GET("rest/v1/course_lessons")
    suspend fun getCourseLessons(
        @Query("module_id") moduleIdFilter: String,
        @Query("order") order: String = "sort_order.asc",
    ): List<CourseLesson>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/course_lessons")
    suspend fun createCourseLesson(@Body lesson: CourseLessonInsert): List<CourseLesson>

    // Enrollments & lesson progress
    @GET("rest/v1/enrollments")
    suspend fun getEnrollments(
        @Query("user_id") userIdFilter: String,
        @Query("product_id") productIdFilter: String? = null,
    ): List<Enrollment>

    @Headers("Prefer: return=representation")
    @PATCH("rest/v1/enrollments")
    suspend fun updateEnrollment(
        @Query("id") idFilter: String,
        @Body fields: Map<String, @JvmSuppressWildcards Any?>,
    ): List<Enrollment>

    @GET("rest/v1/lesson_progress")
    suspend fun getLessonProgress(@Query("user_id") userIdFilter: String): List<LessonProgress>

    @Headers("Prefer: return=representation,resolution=merge-duplicates")
    @POST("rest/v1/lesson_progress")
    suspend fun upsertLessonProgress(@Body payload: LessonProgressUpsert): List<LessonProgress>

    // Subscriptions
    @GET("rest/v1/subscriptions")
    suspend fun getSubscriptions(
        @Query("user_id") userIdFilter: String? = null,
        @Query("creator_id") creatorIdFilter: String? = null,
        @Query("order") order: String = "created_at.desc",
    ): List<SubscriptionRecord>

    @Headers("Prefer: return=representation")
    @PATCH("rest/v1/subscriptions")
    suspend fun updateSubscription(
        @Query("id") idFilter: String,
        @Body fields: Map<String, @JvmSuppressWildcards Any?>,
    ): List<SubscriptionRecord>

    // Coupons
    @GET("rest/v1/coupons")
    suspend fun getCoupons(
        @Query("creator_id") creatorIdFilter: String? = null,
        @Query("code") codeFilter: String? = null,
        @Query("is_active") activeFilter: String? = null,
        @Query("order") order: String = "created_at.desc",
    ): List<Coupon>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/coupons")
    suspend fun createCoupon(@Body coupon: CouponInsert): List<Coupon>

    @PATCH("rest/v1/coupons")
    suspend fun updateCoupon(
        @Query("id") idFilter: String,
        @Body fields: Map<String, @JvmSuppressWildcards Any?>,
    ): retrofit2.Response<Unit>

    // Orders & Transactions
    @GET("rest/v1/orders")
    suspend fun getOrders(
        @Query("buyer_id") buyerIdFilter: String? = null,
        @Query("creator_id") creatorIdFilter: String? = null,
        @Query("status") statusFilter: String? = null,
        @Query("order") order: String = "created_at.desc",
    ): List<OrderRecord>

    @GET("rest/v1/transactions")
    suspend fun getTransactions(
        @Query("creator_id") creatorIdFilter: String? = null,
        @Query("order") order: String = "created_at.desc",
    ): List<TransactionRecord>

    // Affiliates, Clicks, Commissions, Payouts
    @GET("rest/v1/affiliates")
    suspend fun getAffiliates(
        @Query("user_id") userIdFilter: String? = null,
        @Query("order") order: String = "created_at.desc",
    ): List<AffiliateProfile>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/affiliates")
    suspend fun registerAffiliate(@Body payload: AffiliateInsert): List<AffiliateProfile>

    @Headers("Prefer: return=representation")
    @PATCH("rest/v1/affiliates")
    suspend fun updateAffiliate(
        @Query("id") idFilter: String,
        @Body fields: Map<String, @JvmSuppressWildcards Any?>,
    ): List<AffiliateProfile>

    @GET("rest/v1/affiliate_clicks")
    suspend fun getAffiliateClicks(@Query("affiliate_code") codeFilter: String): List<AffiliateClick>

    @POST("rest/v1/affiliate_clicks")
    suspend fun recordAffiliateClick(@Body click: AffiliateClickInsert): retrofit2.Response<Unit>

    @GET("rest/v1/commissions")
    suspend fun getCommissions(
        @Query("affiliate_id") affiliateIdFilter: String? = null,
        @Query("order") order: String = "created_at.desc",
    ): List<CommissionRecord>

    @PATCH("rest/v1/commissions")
    suspend fun updateCommission(
        @Query("id") idFilter: String,
        @Body fields: Map<String, @JvmSuppressWildcards Any?>,
    ): retrofit2.Response<Unit>

    @GET("rest/v1/payouts")
    suspend fun getPayouts(
        @Query("user_id") userIdFilter: String? = null,
        @Query("order") order: String = "created_at.desc",
    ): List<PayoutRecord>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/payouts")
    suspend fun createPayoutRequest(@Body payload: PayoutInsert): List<PayoutRecord>

    @PATCH("rest/v1/payouts")
    suspend fun updatePayout(
        @Query("id") idFilter: String,
        @Body fields: Map<String, @JvmSuppressWildcards Any?>,
    ): retrofit2.Response<Unit>

    // Reviews
    @GET("rest/v1/reviews")
    suspend fun getReviews(
        @Query("product_id") productIdFilter: String,
        @Query("order") order: String = "created_at.desc",
    ): List<ReviewRecord>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/reviews")
    suspend fun createReview(@Body review: ReviewInsert): List<ReviewRecord>

    // Abandoned carts & Campaigns
    @GET("rest/v1/abandoned_carts")
    suspend fun getAbandonedCarts(
        @Query("creator_id") creatorIdFilter: String,
        @Query("order") order: String = "created_at.desc",
    ): List<AbandonedCart>

    @POST("rest/v1/abandoned_carts")
    suspend fun logAbandonedCart(@Body payload: AbandonedCartInsert): retrofit2.Response<Unit>

    @PATCH("rest/v1/abandoned_carts")
    suspend fun updateAbandonedCart(
        @Query("id") idFilter: String,
        @Body fields: Map<String, @JvmSuppressWildcards Any?>,
    ): retrofit2.Response<Unit>

    @GET("rest/v1/campaigns")
    suspend fun getCampaigns(
        @Query("creator_id") creatorIdFilter: String,
        @Query("order") order: String = "created_at.desc",
    ): List<CampaignRecord>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/campaigns")
    suspend fun createCampaign(@Body campaign: CampaignInsert): List<CampaignRecord>

    // Notifications
    @GET("rest/v1/notifications")
    suspend fun getNotifications(
        @Query("user_id") userIdFilter: String,
        @Query("order") order: String = "created_at.desc",
    ): List<NotificationRecord>

    @PATCH("rest/v1/notifications")
    suspend fun markNotificationRead(
        @Query("id") idFilter: String,
        @Body fields: Map<String, @JvmSuppressWildcards Any?>,
    ): retrofit2.Response<Unit>

    // Refunds & Platform settings
    @GET("rest/v1/refund_requests")
    suspend fun getRefundRequests(
        @Query("requester_id") requesterFilter: String? = null,
        @Query("order") order: String = "created_at.desc",
    ): List<RefundRequest>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/refund_requests")
    suspend fun createRefundRequest(@Body payload: RefundInsert): List<RefundRequest>

    @PATCH("rest/v1/refund_requests")
    suspend fun updateRefundRequest(
        @Query("id") idFilter: String,
        @Body fields: Map<String, @JvmSuppressWildcards Any?>,
    ): retrofit2.Response<Unit>

    @GET("rest/v1/platform_settings")
    suspend fun getPlatformSettings(@Query("id") idFilter: String = "eq.1"): List<PlatformSettings>

    @Headers("Prefer: return=representation")
    @PATCH("rest/v1/platform_settings")
    suspend fun updatePlatformSettings(
        @Query("id") idFilter: String = "eq.1",
        @Body fields: Map<String, @JvmSuppressWildcards Any?>,
    ): List<PlatformSettings>
}



interface KoraFunctionsApi {
    @POST("functions/v1/init-payment")
    suspend fun initPayment(@Body req: InitPaymentRequest): InitPaymentResponse

    @POST("functions/v1/verify-payment")
    suspend fun verifyPayment(@Body req: VerifyPaymentRequest): VerifyPaymentResponse

    @POST("functions/v1/get-download-url")
    suspend fun getDownloadUrl(@Body req: DownloadUrlRequest): DownloadUrlResponse
}



class KoraApiClientProvider(
    private val sessionStorage: SessionStorage,
    private val supabaseAuth: SupabaseAuthClient,
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val refreshLock = Any()

    /**
     * Refreshes a rejected access token once, while serializing refresh-token rotation.
     * Supabase refresh tokens are single-use, so concurrent 401 responses must not
     * attempt to exchange the same stored refresh token at the same time.
     */
    private fun refreshAccessToken(rejectedAccessToken: String): String? = synchronized(refreshLock) {
        runBlocking {
            val latest = sessionStorage.current()
            if (latest.authProvider != "supabase") return@runBlocking null

            // Another request may already have refreshed this session.
            val latestAccessToken = latest.accessToken.orEmpty()
            if (latestAccessToken.isNotBlank() && latestAccessToken != rejectedAccessToken) {
                return@runBlocking latestAccessToken
            }

            val refreshToken = latest.refreshToken.orEmpty()
            if (refreshToken.isBlank()) return@runBlocking null

            try {
                val refreshed = supabaseAuth.refresh(refreshToken)
                sessionStorage.saveSession(
                    refreshed.accessToken,
                    refreshed.refreshToken,
                    refreshed.userId,
                    refreshed.email.ifBlank { latest.email.orEmpty() },
                    "supabase",
                )
                refreshed.accessToken
            } catch (error: Exception) {
                // Keep the stored session intact on network/server errors. A user can retry
                // when connectivity returns; never erase credentials on a transient failure.
                null
            }
        }
    }

    private val supabaseAuthInterceptor = Interceptor { chain ->
        val original = chain.request()
        val session = runBlocking { sessionStorage.current() }
        val builder = original.newBuilder()
            .removeHeader("Authorization")
            // Supabase REST and Edge Functions require the project API key on every request,
            // including public marketplace reads made before the user signs in.
            .header("apikey", AppConfig.supabaseApiKey)

        val initialToken = if (session.authProvider == "supabase") session.accessToken else null
        if (!initialToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $initialToken")
        }

        val firstResponse = chain.proceed(builder.build())
        if (firstResponse.code != 401 || initialToken.isNullOrBlank()) {
            return@Interceptor firstResponse
        }

        // Only refresh for the backend's explicit expired/invalid Supabase-session response.
        // Other 401 responses may represent permissions or endpoint-specific authorization.
        val errorBody = runCatching { firstResponse.peekBody(64 * 1024).string() }.getOrDefault("")
        if (!errorBody.contains("Supabase session is invalid or expired", ignoreCase = true)) {
            return@Interceptor firstResponse
        }

        val refreshedToken = refreshAccessToken(initialToken)
        if (refreshedToken.isNullOrBlank()) return@Interceptor firstResponse

        firstResponse.close()
        val retry = original.newBuilder()
            .removeHeader("Authorization")
            .header("apikey", AppConfig.supabaseApiKey)
            .header("Authorization", "Bearer $refreshedToken")
            .build()
        chain.proceed(retry)
    }

    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(supabaseAuthInterceptor)
        .addInterceptor(logging)
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private fun buildRetrofit(): Retrofit {
        val baseUrl = if (AppConfig.isBackendConfigured) {
            "${AppConfig.koraApiUrl}/"
        } else {
            "https://unconfigured.kora.invalid/"
        }
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }

    val restApi: KoraRestApi get() = buildRetrofit().create(KoraRestApi::class.java)
    val functionsApi: KoraFunctionsApi get() = buildRetrofit().create(KoraFunctionsApi::class.java)
}
