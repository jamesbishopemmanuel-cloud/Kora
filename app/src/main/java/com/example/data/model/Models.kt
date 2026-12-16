package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AuthUserDto(
    val id: String,
    val email: String? = null,
    @Json(name = "email_confirmed_at") val emailConfirmedAt: String? = null,
    @Json(name = "user_metadata") val userMetadata: Map<String, String> = emptyMap(),
    // Supabase may return an obfuscated user with no identities when an email is already registered.
    val identities: List<AuthIdentityDto>? = null,
)

@JsonClass(generateAdapter = true)
data class AuthIdentityDto(
    @Json(name = "identity_id") val identityId: String? = null,
)

@JsonClass(generateAdapter = true)
data class AuthTokenResponse(
    @Json(name = "access_token") val accessToken: String? = null,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "expires_in") val expiresIn: Long? = null,
    val user: AuthUserDto? = null,
)

@JsonClass(generateAdapter = true)
data class SignUpRequest(
    val email: String,
    val password: String,
    val data: Map<String, String> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class SignInPasswordRequest(
    val email: String,
    val password: String,
)

@JsonClass(generateAdapter = true)
data class RefreshTokenRequest(
    @Json(name = "refresh_token") val refreshToken: String,
)

@JsonClass(generateAdapter = true)
data class GoogleIdTokenRequest(
    val provider: String = "google",
    @Json(name = "id_token") val idToken: String,
)

@JsonClass(generateAdapter = true)
data class RecoverPasswordRequest(
    val email: String,
)

@JsonClass(generateAdapter = true)
data class ResendVerificationRequest(
    val type: String = "signup",
    val email: String,
)

@JsonClass(generateAdapter = true)
data class UserProfile(
    val id: String,
    val email: String = "",
    @Json(name = "full_name") val fullName: String = "",
    val username: String = "",
    val role: String = "customer",
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "store_name") val storeName: String? = null,
    @Json(name = "store_description") val storeDescription: String? = null,
    @Json(name = "bank_name") val bankName: String? = null,
    @Json(name = "account_number") val accountNumber: String? = null,
    @Json(name = "account_name") val accountName: String? = null,
    @Json(name = "is_verified") val isVerified: Boolean = false,
    @Json(name = "is_suspended") val isSuspended: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProfileUpsert(
    val id: String,
    val email: String,
    @Json(name = "full_name") val fullName: String,
    val username: String,
    val role: String,
    @Json(name = "store_name") val storeName: String? = null,
    // The deployed profiles table may not contain this legacy column.
    @Json(ignore = true) val storeDescription: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProfileUpdate(
    @Json(name = "full_name") val fullName: String? = null,
    @Json(name = "store_name") val storeName: String? = null,
    // Store descriptions are kept in Appwrite account preferences, not this legacy table.
    @Json(ignore = true) val storeDescription: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "bank_name") val bankName: String? = null,
    @Json(name = "account_number") val accountNumber: String? = null,
    @Json(name = "account_name") val accountName: String? = null,
    val role: String? = null,
    @Json(name = "is_verified") val isVerified: Boolean? = null,
    @Json(name = "is_suspended") val isSuspended: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class Product(
    val id: String = "",
    @Json(name = "creator_id") val creatorId: String = "",
    val title: String = "",
    val slug: String = "",
    val description: String = "",
    @Json(name = "hero_tagline") val heroTagline: String? = null,
    @Json(name = "product_type") val productType: String = "ebook",
    val category: String = "Digital",
    val price: Double = 0.0,
    @Json(name = "compare_at_price") val compareAtPrice: Double? = null,
    val currency: String = "NGN",
    @Json(name = "cover_image_url") val coverImageUrl: String? = null,
    @Json(name = "asset_path") val assetPath: String? = null,
    @Json(name = "asset_file_name") val assetFileName: String? = null,
    @Json(name = "affiliate_enabled") val affiliateEnabled: Boolean = true,
    @Json(name = "affiliate_commission_pct") val affiliateCommissionPct: Double = 15.0,
    @Json(name = "billing_interval") val billingInterval: String? = null,
    @Json(name = "event_date") val eventDate: String? = null,
    @Json(name = "event_venue") val eventVenue: String? = null,
    @Json(name = "upsell_product_id") val upsellProductId: String? = null,
    val status: String = "published",
    @Json(name = "sales_count") val salesCount: Int = 0,
    @Json(name = "rating_avg") val ratingAvg: Double = 0.0,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProductDraftPayload(
    @Json(name = "creator_id") val creatorId: String,
    val title: String,
    val slug: String,
    val description: String,
    @Json(name = "hero_tagline") val heroTagline: String? = null,
    @Json(name = "product_type") val productType: String,
    val category: String,
    val price: Double,
    @Json(name = "compare_at_price") val compareAtPrice: Double? = null,
    val currency: String,
    @Json(name = "cover_image_url") val coverImageUrl: String? = null,
    @Json(name = "asset_path") val assetPath: String? = null,
    @Json(name = "asset_file_name") val assetFileName: String? = null,
    @Json(name = "affiliate_enabled") val affiliateEnabled: Boolean = true,
    @Json(name = "affiliate_commission_pct") val affiliateCommissionPct: Double = 15.0,
    @Json(name = "billing_interval") val billingInterval: String? = null,
    @Json(name = "event_date") val eventDate: String? = null,
    @Json(name = "event_venue") val eventVenue: String? = null,
    @Json(name = "upsell_product_id") val upsellProductId: String? = null,
    val status: String = "published",
)

@JsonClass(generateAdapter = true)
data class CourseModule(
    val id: String = "",
    @Json(name = "product_id") val productId: String = "",
    val title: String = "",
    @Json(name = "sort_order") val sortOrder: Int = 0,
)

@JsonClass(generateAdapter = true)
data class CourseModuleInsert(
    @Json(name = "product_id") val productId: String,
    val title: String,
    @Json(name = "sort_order") val sortOrder: Int,
)

@JsonClass(generateAdapter = true)
data class CourseLesson(
    val id: String = "",
    @Json(name = "module_id") val moduleId: String = "",
    val title: String = "",
    @Json(name = "video_url") val videoUrl: String? = null,
    @Json(name = "content_text") val contentText: String? = null,
    @Json(name = "duration_minutes") val durationMinutes: Int = 10,
    @Json(name = "is_free_preview") val isFreePreview: Boolean = false,
    @Json(name = "sort_order") val sortOrder: Int = 0,
)

@JsonClass(generateAdapter = true)
data class CourseLessonInsert(
    @Json(name = "module_id") val moduleId: String,
    val title: String,
    @Json(name = "video_url") val videoUrl: String? = null,
    @Json(name = "content_text") val contentText: String? = null,
    @Json(name = "duration_minutes") val durationMinutes: Int = 10,
    @Json(name = "is_free_preview") val isFreePreview: Boolean = false,
    @Json(name = "sort_order") val sortOrder: Int = 0,
)

@JsonClass(generateAdapter = true)
data class Enrollment(
    val id: String = "",
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "product_id") val productId: String = "",
    @Json(name = "order_id") val orderId: String? = null,
    @Json(name = "certificate_code") val certificateCode: String? = null,
    @Json(name = "completed_at") val completedAt: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class LessonProgress(
    val id: String = "",
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "lesson_id") val lessonId: String = "",
    val completed: Boolean = false,
    @Json(name = "updated_at") val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class LessonProgressUpsert(
    @Json(name = "user_id") val userId: String,
    @Json(name = "lesson_id") val lessonId: String,
    val completed: Boolean,
)

@JsonClass(generateAdapter = true)
data class SubscriptionRecord(
    val id: String = "",
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "product_id") val productId: String = "",
    @Json(name = "creator_id") val creatorId: String = "",
    val status: String = "active",
    val currency: String = "NGN",
    val amount: Double = 0.0,
    @Json(name = "next_billing_at") val nextBillingAt: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class Coupon(
    val id: String = "",
    @Json(name = "creator_id") val creatorId: String = "",
    val code: String = "",
    @Json(name = "discount_type") val discountType: String = "percent",
    @Json(name = "discount_value") val discountValue: Double = 0.0,
    val currency: String = "NGN",
    @Json(name = "max_uses") val maxUses: Int = 100,
    @Json(name = "used_count") val usedCount: Int = 0,
    @Json(name = "expires_at") val expiresAt: String? = null,
    @Json(name = "is_active") val isActive: Boolean = true,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CouponInsert(
    @Json(name = "creator_id") val creatorId: String,
    val code: String,
    @Json(name = "discount_type") val discountType: String,
    @Json(name = "discount_value") val discountValue: Double,
    val currency: String,
    @Json(name = "max_uses") val maxUses: Int,
    @Json(name = "is_active") val isActive: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class OrderRecord(
    val id: String = "",
    @Json(name = "buyer_id") val buyerId: String? = null,
    @Json(name = "buyer_email") val buyerEmail: String = "",
    @Json(name = "buyer_name") val buyerName: String = "",
    @Json(name = "buyer_phone") val buyerPhone: String? = null,
    @Json(name = "creator_id") val creatorId: String = "",
    @Json(name = "product_id") val productId: String = "",
    @Json(name = "upsell_product_id") val upsellProductId: String? = null,
    @Json(name = "coupon_code") val couponCode: String? = null,
    @Json(name = "affiliate_code") val affiliateCode: String? = null,
    val subtotal: Double = 0.0,
    @Json(name = "discount_amount") val discountAmount: Double = 0.0,
    @Json(name = "total_amount") val totalAmount: Double = 0.0,
    val currency: String = "NGN",
    val status: String = "pending",
    val reference: String = "",
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class TransactionRecord(
    val id: String = "",
    @Json(name = "order_id") val orderId: String = "",
    @Json(name = "creator_id") val creatorId: String = "",
    val reference: String = "",
    val gateway: String = "paystack",
    @Json(name = "payment_method") val paymentMethod: String? = null,
    val amount: Double = 0.0,
    @Json(name = "platform_fee") val platformFee: Double = 0.0,
    @Json(name = "creator_net") val creatorNet: Double = 0.0,
    val currency: String = "NGN",
    val status: String = "pending",
    @Json(name = "gateway_response") val gatewayResponse: String? = null,
    @Json(name = "verified_at") val verifiedAt: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class AffiliateProfile(
    val id: String = "",
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "affiliate_code") val affiliateCode: String = "",
    val status: String = "pending",
    @Json(name = "payout_bank") val payoutBank: String? = null,
    @Json(name = "payout_account") val payoutAccount: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class AffiliateInsert(
    @Json(name = "user_id") val userId: String,
    @Json(name = "affiliate_code") val affiliateCode: String,
    @Json(name = "payout_bank") val payoutBank: String,
    @Json(name = "payout_account") val payoutAccount: String,
)

@JsonClass(generateAdapter = true)
data class AffiliateClick(
    val id: String = "",
    @Json(name = "affiliate_code") val affiliateCode: String = "",
    @Json(name = "product_id") val productId: String = "",
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class AffiliateClickInsert(
    @Json(name = "affiliate_code") val affiliateCode: String,
    @Json(name = "product_id") val productId: String,
)

@JsonClass(generateAdapter = true)
data class CommissionRecord(
    val id: String = "",
    @Json(name = "affiliate_id") val affiliateId: String = "",
    @Json(name = "order_id") val orderId: String = "",
    @Json(name = "product_id") val productId: String = "",
    val amount: Double = 0.0,
    val currency: String = "NGN",
    val status: String = "pending",
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class PayoutRecord(
    val id: String = "",
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "payout_type") val payoutType: String = "creator",
    val amount: Double = 0.0,
    val currency: String = "NGN",
    @Json(name = "bank_details") val bankDetails: String = "",
    val status: String = "pending",
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class PayoutInsert(
    @Json(name = "user_id") val userId: String,
    @Json(name = "payout_type") val payoutType: String,
    val amount: Double,
    val currency: String,
    @Json(name = "bank_details") val bankDetails: String,
)

@JsonClass(generateAdapter = true)
data class ReviewRecord(
    val id: String = "",
    @Json(name = "product_id") val productId: String = "",
    @Json(name = "reviewer_id") val reviewerId: String = "",
    @Json(name = "reviewer_name") val reviewerName: String = "",
    val rating: Int = 5,
    val comment: String = "",
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ReviewInsert(
    @Json(name = "product_id") val productId: String,
    @Json(name = "reviewer_id") val reviewerId: String,
    @Json(name = "reviewer_name") val reviewerName: String,
    val rating: Int,
    val comment: String,
)

@JsonClass(generateAdapter = true)
data class AbandonedCart(
    val id: String = "",
    @Json(name = "creator_id") val creatorId: String = "",
    @Json(name = "product_id") val productId: String = "",
    @Json(name = "buyer_email") val buyerEmail: String = "",
    val amount: Double = 0.0,
    val currency: String = "NGN",
    @Json(name = "reminder_sent") val reminderSent: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class AbandonedCartInsert(
    @Json(name = "creator_id") val creatorId: String,
    @Json(name = "product_id") val productId: String,
    @Json(name = "buyer_email") val buyerEmail: String,
    val amount: Double,
    val currency: String,
)

@JsonClass(generateAdapter = true)
data class CampaignRecord(
    val id: String = "",
    @Json(name = "creator_id") val creatorId: String = "",
    val title: String = "",
    val subject: String = "",
    val body: String = "",
    val channel: String = "email",
    @Json(name = "sent_count") val sentCount: Int = 0,
    val status: String = "draft",
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CampaignInsert(
    @Json(name = "creator_id") val creatorId: String,
    val title: String,
    val subject: String,
    val body: String,
    val channel: String = "email",
    val status: String = "sent",
)

@JsonClass(generateAdapter = true)
data class NotificationRecord(
    val id: String = "",
    @Json(name = "user_id") val userId: String = "",
    val title: String = "",
    val message: String = "",
    @Json(name = "is_read") val isRead: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class RefundRequest(
    val id: String = "",
    @Json(name = "order_id") val orderId: String = "",
    @Json(name = "requester_id") val requesterId: String = "",
    val reason: String = "",
    val status: String = "pending",
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class RefundInsert(
    @Json(name = "order_id") val orderId: String,
    @Json(name = "requester_id") val requesterId: String,
    val reason: String,
)

@JsonClass(generateAdapter = true)
data class PlatformSettings(
    val id: Int = 1,
    @Json(name = "platform_fee_pct") val platformFeePct: Double = 4.0,
    @Json(name = "paystack_enabled") val paystackEnabled: Boolean = true,
    @Json(name = "default_currency") val defaultCurrency: String = "NGN",
    @Json(name = "updated_at") val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class InitPaymentRequest(
    @Json(name = "product_id") val productId: String,
    @Json(name = "upsell_product_id") val upsellProductId: String? = null,
    @Json(name = "coupon_code") val couponCode: String? = null,
    @Json(name = "affiliate_code") val affiliateCode: String? = null,
    @Json(name = "buyer_name") val buyerName: String,
    @Json(name = "buyer_email") val buyerEmail: String,
    @Json(name = "buyer_phone") val buyerPhone: String,
    @Json(name = "callback_url") val callbackUrl: String = "kora://pay/callback",
)

@JsonClass(generateAdapter = true)
data class InitPaymentResponse(
    val reference: String = "",
    @Json(name = "order_id") val orderId: String = "",
    @Json(name = "authorization_url") val authorizationUrl: String = "",
    @Json(name = "access_code") val accessCode: String = "",
    val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class VerifyPaymentRequest(
    val reference: String,
)

@JsonClass(generateAdapter = true)
data class VerifyPaymentResponse(
    val verified: Boolean = false,
    val status: String = "",
    val reference: String = "",
    @Json(name = "download_url") val downloadUrl: String? = null,
    @Json(name = "file_name") val fileName: String? = null,
    val message: String? = null,
    val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class DownloadUrlRequest(
    @Json(name = "product_id") val productId: String,
)

@JsonClass(generateAdapter = true)
data class DownloadUrlResponse(
    @Json(name = "download_url") val downloadUrl: String? = null,
    @Json(name = "file_name") val fileName: String? = null,
    val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class StorageUploadResponse(
    @Json(name = "Key") val key: String? = null,
    @Json(name = "Id") val id: String? = null,
)
