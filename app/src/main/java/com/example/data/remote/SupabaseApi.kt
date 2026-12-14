package com.example.data.remote

import com.example.core.AppConfig
import com.example.data.local.SessionStorage
import com.example.data.model.*
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.*
import java.io.IOException
import java.util.concurrent.TimeUnit

interface SupabaseAuthApi {
    @POST("auth/v1/signup")
    suspend fun signUp(@Body body: SignUpRequest): AuthTokenResponse

    @POST("auth/v1/token?grant_type=password")
    suspend fun signInWithPassword(@Body body: SignInPasswordRequest): AuthTokenResponse

    @POST("auth/v1/token?grant_type=refresh_token")
    suspend fun refreshToken(@Body body: RefreshTokenRequest): AuthTokenResponse

    @POST("auth/v1/token?grant_type=id_token")
    suspend fun signInWithGoogleIdToken(@Body body: GoogleIdTokenRequest): AuthTokenResponse

    @POST("auth/v1/recover")
    suspend fun recoverPassword(@Body body: RecoverPasswordRequest): retrofit2.Response<Unit>

    @POST("auth/v1/resend")
    suspend fun resendVerification(@Body body: ResendVerificationRequest): retrofit2.Response<Unit>

    @GET("auth/v1/user")
    suspend fun getCurrentUser(): AuthUserDto

    @POST("auth/v1/logout")
    suspend fun logout(): retrofit2.Response<Unit>
}

interface SupabaseRestApi {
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

interface SupabaseStorageApi {
    @POST("storage/v1/object/{bucket}/{path}")
    suspend fun uploadFile(
        @Path("bucket") bucket: String,
        @Path("path", encoded = true) path: String,
        @Header("x-upsert") upsert: String = "true",
        @Body body: RequestBody,
    ): StorageUploadResponse
}

interface SupabaseFunctionsApi {
    @POST("functions/v1/init-payment")
    suspend fun initPayment(@Body req: InitPaymentRequest): InitPaymentResponse

    @POST("functions/v1/verify-payment")
    suspend fun verifyPayment(@Body req: VerifyPaymentRequest): VerifyPaymentResponse

    @POST("functions/v1/get-download-url")
    suspend fun getDownloadUrl(@Body req: DownloadUrlRequest): DownloadUrlResponse
}

class SupabaseClientProvider(private val sessionStorage: SessionStorage) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val authHeaderInterceptor = Interceptor { chain ->
        val original = chain.request()
        val session = runBlocking { sessionStorage.current() }
        val builder = original.newBuilder()
            .header("apikey", AppConfig.supabaseAnonKey)

        val path = original.url.encodedPath
        val isAuthBootstrapRequest =
            path.contains("/auth/v1/token") ||
            path.contains("/auth/v1/signup") ||
            path.contains("/auth/v1/recover") ||
            path.contains("/auth/v1/resend")
        val isStorageRequest = path.startsWith("/storage/v1/")

        if (isAuthBootstrapRequest) {
            // The publishable/legacy anon key identifies the project during sign-in.
            builder.header("Authorization", "Bearer ${AppConfig.supabaseAnonKey}")
        } else {
            val userAccessToken = session.accessToken?.takeIf { it.isNotBlank() }
            if (isStorageRequest && userAccessToken == null) {
                throw IOException("Sign in to Kora before uploading files to Supabase Storage.")
            }
            // Authenticated REST, Functions and Storage calls use the signed-in user's JWT.
            builder.header(
                "Authorization",
                "Bearer ${userAccessToken ?: AppConfig.supabaseAnonKey}"
            )
        }
        chain.proceed(builder.build())
    }

    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authHeaderInterceptor)
        .addInterceptor(logging)
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private fun buildRetrofit(): Retrofit {
        val baseUrl = if (AppConfig.isSupabaseConfigured) {
            "${AppConfig.supabaseUrl}/"
        } else {
            "https://unconfigured.supabase.invalid/"
        }
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }

    val authApi: SupabaseAuthApi get() = buildRetrofit().create(SupabaseAuthApi::class.java)
    val restApi: SupabaseRestApi get() = buildRetrofit().create(SupabaseRestApi::class.java)
    val storageApi: SupabaseStorageApi get() = buildRetrofit().create(SupabaseStorageApi::class.java)
    val functionsApi: SupabaseFunctionsApi get() = buildRetrofit().create(SupabaseFunctionsApi::class.java)
}
