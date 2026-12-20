package com.example.ui

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.AppConfig
import com.example.data.local.SessionStorage
import com.example.data.local.StoredSession
import com.example.data.model.*
import com.example.data.repository.KoraRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class PaymentFlowStage {
    IDLE,
    INITIALIZING,
    AWAITING_GATEWAY,
    VERIFYING,
    VERIFIED_PAID,
    FAILED,
}

data class CheckoutState(
    val product: Product? = null,
    val upsellProduct: Product? = null,
    val includeUpsell: Boolean = false,
    val buyerName: String = "",
    val buyerEmail: String = "",
    val buyerPhone: String = "",
    val couponInput: String = "",
    val appliedCoupon: Coupon? = null,
    val affiliateCode: String? = null,
    val stage: PaymentFlowStage = PaymentFlowStage.IDLE,
    val reference: String = "",
    val authorizationUrl: String = "",
    val statusMessage: String? = null,
    val downloadUrl: String? = null,
    val downloadFileName: String? = null,
) {
    val subtotal: Double
        get() {
            val base = product?.price ?: 0.0
            val upsell = if (includeUpsell && upsellProduct != null && upsellProduct.currency == product?.currency) {
                upsellProduct.price
            } else 0.0
            return base + upsell
        }

    val discountAmount: Double
        get() {
            val c = appliedCoupon ?: return 0.0
            return if (c.discountType == "percent") {
                (subtotal * c.discountValue / 100.0)
            } else {
                minOf(subtotal, c.discountValue)
            }
        }

    val totalAmount: Double
        get() = maxOf(0.0, subtotal - discountAmount)
}

data class KoraUiState(
    val isBackendConfigured: Boolean = AppConfig.isBackendConfigured,
    val isSupabaseConfigured: Boolean = AppConfig.isSupabaseConfigured,
    val isFlutterwaveConfigured: Boolean = AppConfig.isFlutterwaveConfigured,
    val session: StoredSession = StoredSession(),
    val currentProfile: UserProfile? = null,
    val isInitialLoading: Boolean = false,
    val isBusy: Boolean = false,
    val errorBanner: String? = null,
    val successBanner: String? = null,
    val authNotice: String? = null,
    val marketplaceProducts: List<Product> = emptyList(),
    val creators: List<UserProfile> = emptyList(),
    val storefrontCreator: UserProfile? = null,
    val storefrontProducts: List<Product> = emptyList(),
    val selectedProduct: Product? = null,
    val selectedProductReviews: List<ReviewRecord> = emptyList(),
    val selectedCourseModules: List<CourseModule> = emptyList(),
    val selectedCourseLessons: Map<String, List<CourseLesson>> = emptyMap(),
    val creatorProducts: List<Product> = emptyList(),
    val creatorOrders: List<OrderRecord> = emptyList(),
    val creatorTransactions: List<TransactionRecord> = emptyList(),
    val creatorCoupons: List<Coupon> = emptyList(),
    val creatorAbandonedCarts: List<AbandonedCart> = emptyList(),
    val creatorCampaigns: List<CampaignRecord> = emptyList(),
    val creatorPayouts: List<PayoutRecord> = emptyList(),
    val buyerOrders: List<OrderRecord> = emptyList(),
    val enrollments: List<Enrollment> = emptyList(),
    val lessonProgress: List<LessonProgress> = emptyList(),
    val subscriptions: List<SubscriptionRecord> = emptyList(),
    val affiliateProfile: AffiliateProfile? = null,
    val affiliateClicks: List<AffiliateClick> = emptyList(),
    val affiliateCommissions: List<CommissionRecord> = emptyList(),
    val affiliatePayouts: List<PayoutRecord> = emptyList(),
    val notifications: List<NotificationRecord> = emptyList(),
    val myRefunds: List<RefundRequest> = emptyList(),
    val checkout: CheckoutState = CheckoutState(),
    // Admin collections
    val adminUsers: List<UserProfile> = emptyList(),
    val adminProducts: List<Product> = emptyList(),
    val adminOrders: List<OrderRecord> = emptyList(),
    val adminTransactions: List<TransactionRecord> = emptyList(),
    val adminAffiliates: List<AffiliateProfile> = emptyList(),
    val adminCommissions: List<CommissionRecord> = emptyList(),
    val adminPayouts: List<PayoutRecord> = emptyList(),
    val adminRefunds: List<RefundRequest> = emptyList(),
    val platformSettings: PlatformSettings = PlatformSettings(),
    val pendingNavigationTarget: String? = null,
)

class KoraViewModel(
    private val repository: KoraRepository,
    private val sessionStorage: SessionStorage,
) : ViewModel() {

    private val _uiState = MutableStateFlow(KoraUiState())
    val uiState: StateFlow<KoraUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.sessionFlow.collect { stored ->
                _uiState.update { it.copy(session = stored) }
            }
        }
        bootstrap()
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorBanner = null, successBanner = null, authNotice = null) }
    }

    fun consumePendingNavigation() {
        _uiState.update { it.copy(pendingNavigationTarget = null) }
    }

    fun bootstrap() {
        viewModelScope.launch {
            _uiState.update { it.copy(isInitialLoading = true, errorBanner = null) }
            if (AppConfig.isSupabaseConfigured) {
                repository.refreshSessionIfNeeded().onSuccess { profile ->
                    _uiState.update { it.copy(currentProfile = profile) }
                    if (profile != null) loadUserWorkspace(profile)
                }
            }
            if (AppConfig.isBackendConfigured) refreshMarketplace()
            _uiState.update { it.copy(isInitialLoading = false) }
        }
    }

    fun refreshMarketplace() {
        viewModelScope.launch {
            val productsRes = repository.getPublishedProducts()
            val creatorsRes = repository.getAllCreators()
            _uiState.update { state ->
                state.copy(
                    marketplaceProducts = productsRes.getOrElse { state.marketplaceProducts },
                    creators = creatorsRes.getOrElse { state.creators },
                    errorBanner = productsRes.exceptionOrNull()?.message ?: state.errorBanner,
                )
            }
        }
    }

    private fun loadUserWorkspace(profile: UserProfile) {
        viewModelScope.launch {
            val orders = repository.getBuyerOrders(profile.id).getOrDefault(emptyList())
            val enrollments = repository.getEnrollments(profile.id).getOrDefault(emptyList())
            val progress = repository.getLessonProgress(profile.id).getOrDefault(emptyList())
            val subs = repository.getUserSubscriptions(profile.id).getOrDefault(emptyList())
            val notifs = repository.getNotifications(profile.id).getOrDefault(emptyList())
            val refunds = repository.getRefundRequests(profile.id).getOrDefault(emptyList())
            val aff = repository.getMyAffiliateProfile(profile.id).getOrNull()
            val clicks = if (aff != null) repository.getAffiliateClicks(aff.affiliateCode).getOrDefault(emptyList()) else emptyList()
            val comms = if (aff != null) repository.getAffiliateCommissions(aff.id).getOrDefault(emptyList()) else emptyList()
            val payouts = repository.getMyPayouts(profile.id).getOrDefault(emptyList())

            _uiState.update {
                it.copy(
                    buyerOrders = orders,
                    enrollments = enrollments,
                    lessonProgress = progress,
                    subscriptions = subs,
                    notifications = notifs,
                    myRefunds = refunds,
                    affiliateProfile = aff,
                    affiliateClicks = clicks,
                    affiliateCommissions = comms,
                    affiliatePayouts = payouts.filter { p -> p.payoutType == "affiliate" },
                    creatorPayouts = payouts.filter { p -> p.payoutType == "creator" },
                )
            }

            // Creator Studio is available to every registered account.
            loadCreatorWorkspace(profile.id)
            if (profile.role == "admin") {
                loadAdminWorkspace()
            }
        }
    }

    fun loadCreatorWorkspace(creatorId: String) {
        viewModelScope.launch {
            val products = repository.getCreatorProducts(creatorId).getOrDefault(emptyList())
            val orders = repository.getCreatorOrders(creatorId).getOrDefault(emptyList())
            val txns = repository.getCreatorTransactions(creatorId).getOrDefault(emptyList())
            val coupons = repository.getCreatorCoupons(creatorId).getOrDefault(emptyList())
            val carts = repository.getAbandonedCarts(creatorId).getOrDefault(emptyList())
            val campaigns = repository.getCampaigns(creatorId).getOrDefault(emptyList())
            val payouts = repository.getMyPayouts(creatorId).getOrDefault(emptyList()).filter { it.payoutType == "creator" }
            _uiState.update {
                it.copy(
                    creatorProducts = products,
                    creatorOrders = orders,
                    creatorTransactions = txns,
                    creatorCoupons = coupons,
                    creatorAbandonedCarts = carts,
                    creatorCampaigns = campaigns,
                    creatorPayouts = payouts,
                )
            }
        }
    }

    fun loadAdminWorkspace() {
        viewModelScope.launch {
            val users = repository.getAllProfiles().getOrDefault(emptyList())
            val products = repository.getAllProductsAdmin().getOrDefault(emptyList())
            val orders = repository.getAllOrdersAdmin().getOrDefault(emptyList())
            val txns = repository.getAllTransactionsAdmin().getOrDefault(emptyList())
            val affs = repository.getAllAffiliatesAdmin().getOrDefault(emptyList())
            val comms = repository.getAllCommissionsAdmin().getOrDefault(emptyList())
            val payouts = repository.getAllPayoutsAdmin().getOrDefault(emptyList())
            val refunds = repository.getRefundRequests(null).getOrDefault(emptyList())
            val settings = repository.getPlatformSettings().getOrDefault(PlatformSettings())
            _uiState.update {
                it.copy(
                    adminUsers = users,
                    adminProducts = products,
                    adminOrders = orders,
                    adminTransactions = txns,
                    adminAffiliates = affs,
                    adminCommissions = comms,
                    adminPayouts = payouts,
                    adminRefunds = refunds,
                    platformSettings = settings,
                )
            }
        }
    }

    // --- Authentication Actions ---

    fun signIn(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null, authNotice = null) }
            repository.signIn(email, password)
                .onSuccess { profile ->
                    _uiState.update { it.copy(isBusy = false, currentProfile = profile, successBanner = "Welcome back, ${profile.fullName.ifBlank { profile.username }}!") }
                    loadUserWorkspace(profile)
                    refreshMarketplace()
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
                }
        }
    }

    fun signUp(
        email: String,
        password: String,
        fullName: String,
        username: String,
        role: String,
        storeName: String,
        onSuccess: (needsVerification: Boolean) -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null, authNotice = null) }
            repository.signUp(email, password, fullName, username, role, storeName)
                .onSuccess { profile ->
                    if (profile == null) {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                authNotice = "Supabase created your account. Check your email for a verification message if verification is enabled.",
                            )
                        }
                        onSuccess(true)
                    } else {
                        _uiState.update { it.copy(isBusy = false, currentProfile = profile, successBanner = "Account created!") }
                        loadUserWorkspace(profile)
                        refreshMarketplace()
                        onSuccess(false)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
                }
        }
    }

    fun recoverPassword(email: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null, authNotice = null) }
            repository.recoverPassword(email)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, authNotice = "Password reset link sent to $email.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
                }
        }
    }

    fun resendVerification(email: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null, authNotice = null) }
            repository.resendVerification(email)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, authNotice = "Verification email re-sent to $email.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
                }
        }
    }

    fun logout(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.logout()
            _uiState.update {
                it.copy(
                    currentProfile = null,
                    buyerOrders = emptyList(),
                    enrollments = emptyList(),
                    creatorProducts = emptyList(),
                    creatorOrders = emptyList(),
                    creatorTransactions = emptyList(),
                    affiliateProfile = null,
                    notifications = emptyList(),
                    successBanner = "Signed out securely",
                )
            }
            onDone()
        }
    }

    // --- Profile & Settings ---

    fun updateMyProfile(
        fullName: String,
        storeName: String,
        storeDescription: String,
        bankName: String,
        accountNumber: String,
        accountName: String,
        avatarUri: Uri? = null,
        contentResolver: ContentResolver? = null,
    ) {
        val profile = _uiState.value.currentProfile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            var uploadedAvatarUrl = profile.avatarUrl
            if (avatarUri != null && contentResolver != null) {
                val path = "${profile.id}/avatar_${System.currentTimeMillis()}.jpg"
                repository.uploadUriToBucket(contentResolver, avatarUri, "avatars", path, "image/jpeg")
                    .onSuccess { uploadedAvatarUrl = it }
                    .onFailure { err ->
                        _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
                        return@launch
                    }
            }
            repository.updateProfile(
                profile.id,
                ProfileUpdate(
                    fullName = fullName.trim(),
                    storeName = storeName.trim().ifBlank { null },
                    storeDescription = storeDescription.trim().ifBlank { null },
                    avatarUrl = uploadedAvatarUrl,
                    bankName = bankName.trim().ifBlank { null },
                    accountNumber = accountNumber.trim().ifBlank { null },
                    accountName = accountName.trim().ifBlank { null },
                ),
            ).onSuccess { updated ->
                _uiState.update { it.copy(isBusy = false, currentProfile = updated, successBanner = "Profile settings saved") }
                refreshMarketplace()
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
            }
        }
    }

    fun updateAccountProfile(fullName: String, storeName: String, storeDescription: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            repository.updateSupabaseAccountProfile(fullName, storeName, storeDescription)
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            currentProfile = updated,
                            successBanner = "Account profile saved to Supabase",
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(isBusy = false, errorBanner = error.message ?: "Unable to save account profile.")
                    }
                }
        }
    }

    fun switchRoleToCreator() {
        val profile = _uiState.value.currentProfile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            repository.updateProfile(
                profile.id,
                ProfileUpdate(
                    role = "creator",
                    storeName = profile.storeName ?: "${profile.fullName.ifBlank { profile.username }} Store",
                    storeDescription = profile.storeDescription ?: "Digital creator storefront on Kavora.",
                ),
            ).onSuccess { updated ->
                _uiState.update { it.copy(isBusy = false, currentProfile = updated, successBanner = "Creator Studio unlocked!") }
                loadCreatorWorkspace(updated.id)
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
            }
        }
    }

    // --- Storefront & Product Details ---

    fun openStorefront(username: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            repository.getProfileByUsername(username)
                .onSuccess { creator ->
                    if (creator == null) {
                        _uiState.update { it.copy(isBusy = false, errorBanner = "Storefront @$username not found.") }
                    } else {
                        val products = repository.getCreatorProducts(creator.id).getOrDefault(emptyList())
                            .filter { it.status == "published" }
                        _uiState.update {
                            it.copy(isBusy = false, storefrontCreator = creator, storefrontProducts = products)
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
                }
        }
    }

    fun openProductDetail(productId: String, referralCode: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            if (!referralCode.isNullOrBlank()) {
                repository.recordAffiliateClick(referralCode, productId)
            }
            repository.getProductById(productId)
                .onSuccess { product ->
                    if (product == null) {
                        _uiState.update { it.copy(isBusy = false, errorBanner = "Product not found.") }
                        return@onSuccess
                    }
                    val reviews = repository.getReviews(product.id).getOrDefault(emptyList())
                    val modules = if (product.productType == "course") {
                        repository.getCourseModules(product.id).getOrDefault(emptyList())
                    } else emptyList()
                    val lessonsMap = mutableMapOf<String, List<CourseLesson>>()
                    modules.forEach { mod ->
                        lessonsMap[mod.id] = repository.getCourseLessons(mod.id).getOrDefault(emptyList())
                    }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            selectedProduct = product,
                            selectedProductReviews = reviews,
                            selectedCourseModules = modules,
                            selectedCourseLessons = lessonsMap,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
                }
        }
    }

    fun submitReview(productId: String, rating: Int, comment: String) {
        val profile = _uiState.value.currentProfile
        if (profile == null) {
            _uiState.update { it.copy(errorBanner = "Please sign in to leave a review.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            repository.postReview(
                ReviewInsert(
                    productId = productId,
                    reviewerId = profile.id,
                    reviewerName = profile.fullName.ifBlank { profile.username },
                    rating = rating,
                    comment = comment.trim(),
                )
            ).onSuccess { created ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        selectedProductReviews = listOf(created) + it.selectedProductReviews,
                        successBanner = "Review posted!",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
            }
        }
    }

    // --- Creator Product CRUD & Courses ---

    fun saveProduct(
        editingProductId: String?,
        title: String,
        description: String,
        heroTagline: String,
        productType: String,
        category: String,
        price: Double,
        compareAtPrice: Double?,
        currency: String,
        affiliateEnabled: Boolean,
        affiliateCommissionPct: Double,
        billingInterval: String?,
        eventDate: String?,
        eventVenue: String?,
        upsellProductId: String?,
        status: String,
        coverUri: Uri?,
        coverMimeType: String,
        assetUri: Uri?,
        assetFileName: String?,
        assetMimeType: String,
        contentResolver: ContentResolver,
        onSaved: (Product) -> Unit,
    ) {
        val creator = _uiState.value.currentProfile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            val existing = _uiState.value.creatorProducts.firstOrNull { it.id == editingProductId }
            var coverUrl = existing?.coverImageUrl
            var assetPath = existing?.assetPath
            var finalAssetName = existing?.assetFileName

            // Start both independent Storage uploads together to avoid serial network wait time.
            val coverUpload = coverUri?.let { uri ->
                async {
                    val path = "${creator.id}/cover_${UUID.randomUUID()}.jpg"
                    repository.uploadUriToBucket(contentResolver, uri, "product-covers", path, coverMimeType)
                }
            }

            val safeName = (assetFileName ?: "asset_${System.currentTimeMillis()}")
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val assetUpload = assetUri?.let { uri ->
                async {
                    val path = "${creator.id}/${UUID.randomUUID()}_$safeName"
                    repository.uploadUriToBucket(contentResolver, uri, "digital-assets", path, assetMimeType)
                }
            }

            coverUpload?.await()
                ?.onSuccess { coverUrl = it }
                ?.onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = "Cover upload failed: ${err.message}") }
                    return@launch
                }

            assetUpload?.await()
                ?.onSuccess {
                    assetPath = it
                    finalAssetName = assetFileName ?: safeName
                }
                ?.onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = "Digital file upload failed: ${err.message}") }
                    return@launch
                }

            val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-') + "-" + UUID.randomUUID().toString().take(4)

            val result = if (editingProductId == null) {
                repository.createProduct(
                    ProductDraftPayload(
                        creatorId = creator.id,
                        title = title.trim(),
                        slug = slug,
                        description = description.trim(),
                        heroTagline = heroTagline.trim().ifBlank { null },
                        productType = productType,
                        category = category,
                        price = price,
                        compareAtPrice = compareAtPrice,
                        currency = currency,
                        coverImageUrl = coverUrl,
                        assetPath = assetPath,
                        assetFileName = finalAssetName,
                        affiliateEnabled = affiliateEnabled,
                        affiliateCommissionPct = affiliateCommissionPct,
                        billingInterval = if (productType == "subscription") billingInterval ?: "monthly" else null,
                        eventDate = if (productType == "ticket") eventDate?.trim() else null,
                        eventVenue = if (productType == "ticket") eventVenue?.trim() else null,
                        upsellProductId = upsellProductId,
                        status = status,
                    )
                )
            } else {
                repository.updateProduct(
                    editingProductId,
                    mapOf(
                        "title" to title.trim(),
                        "description" to description.trim(),
                        "hero_tagline" to heroTagline.trim().ifBlank { null },
                        "product_type" to productType,
                        "category" to category,
                        "price" to price,
                        "compare_at_price" to compareAtPrice,
                        "currency" to currency,
                        "cover_image_url" to coverUrl,
                        "asset_path" to assetPath,
                        "asset_file_name" to finalAssetName,
                        "affiliate_enabled" to affiliateEnabled,
                        "affiliate_commission_pct" to affiliateCommissionPct,
                        "billing_interval" to if (productType == "subscription") billingInterval ?: "monthly" else null,
                        "event_date" to if (productType == "ticket") eventDate?.trim() else null,
                        "event_venue" to if (productType == "ticket") eventVenue?.trim() else null,
                        "upsell_product_id" to upsellProductId,
                        "status" to status,
                    ),
                )
            }

            result.onSuccess { saved ->
                _uiState.update { it.copy(isBusy = false, successBanner = "Product saved (${saved.status})") }
                loadCreatorWorkspace(creator.id)
                refreshMarketplace()
                onSaved(saved)
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
            }
        }
    }

    fun toggleProductStatus(product: Product) {
        val next = if (product.status == "published") "draft" else "published"
        viewModelScope.launch {
            repository.updateProduct(product.id, mapOf("status" to next))
                .onSuccess {
                    _uiState.update { it.copy(successBanner = "${product.title} marked as $next") }
                    _uiState.value.currentProfile?.id?.let { loadCreatorWorkspace(it) }
                    refreshMarketplace()
                }
                .onFailure { err -> _uiState.update { it.copy(errorBanner = err.message) } }
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.deleteProduct(productId)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, successBanner = "Product deleted") }
                    _uiState.value.currentProfile?.id?.let { loadCreatorWorkspace(it) }
                    refreshMarketplace()
                }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorBanner = err.message) } }
        }
    }

    fun addCourseModule(productId: String, title: String) {
        viewModelScope.launch {
            val nextOrder = _uiState.value.selectedCourseModules.size + 1
            repository.createCourseModule(productId, title.trim(), nextOrder)
                .onSuccess {
                    openProductDetail(productId)
                    _uiState.update { it.copy(successBanner = "Course module added") }
                }
                .onFailure { err -> _uiState.update { it.copy(errorBanner = err.message) } }
        }
    }

    fun addCourseLesson(
        productId: String,
        moduleId: String,
        title: String,
        videoUrl: String,
        contentText: String,
        durationMinutes: Int,
        isFreePreview: Boolean,
    ) {
        viewModelScope.launch {
            val order = (_uiState.value.selectedCourseLessons[moduleId]?.size ?: 0) + 1
            repository.createCourseLesson(
                CourseLessonInsert(
                    moduleId = moduleId,
                    title = title.trim(),
                    videoUrl = videoUrl.trim().ifBlank { null },
                    contentText = contentText.trim().ifBlank { null },
                    durationMinutes = durationMinutes,
                    isFreePreview = isFreePreview,
                    sortOrder = order,
                )
            ).onSuccess {
                openProductDetail(productId)
                _uiState.update { it.copy(successBanner = "Lesson added") }
            }.onFailure { err -> _uiState.update { it.copy(errorBanner = err.message) } }
        }
    }

    // --- Checkout & Server-Verified Payments ---

    fun startCheckout(product: Product) {
        val profile = _uiState.value.currentProfile
        val upsell = product.upsellProductId?.let { uid ->
            _uiState.value.marketplaceProducts.firstOrNull { it.id == uid }
        }
        val referral = _uiState.value.session.pendingReferralCode
        _uiState.update {
            it.copy(
                checkout = CheckoutState(
                    product = product,
                    upsellProduct = upsell,
                    buyerName = profile?.fullName.orEmpty(),
                    buyerEmail = profile?.email ?: _uiState.value.session.email.orEmpty(),
                    affiliateCode = referral,
                    stage = PaymentFlowStage.IDLE,
                )
            )
        }
    }

    fun updateCheckoutFields(name: String, email: String, phone: String, coupon: String, includeUpsell: Boolean) {
        _uiState.update {
            it.copy(
                checkout = it.checkout.copy(
                    buyerName = name,
                    buyerEmail = email,
                    buyerPhone = phone,
                    couponInput = coupon,
                    includeUpsell = includeUpsell,
                )
            )
        }
    }

    fun applyCouponCode() {
        val checkout = _uiState.value.checkout
        val product = checkout.product ?: return
        val creatorId = product.creatorId ?: return
        val code = checkout.couponInput.trim().uppercase()
        if (code.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            repository.validateCoupon(creatorId, code)
                .onSuccess { coupon ->
                    if (coupon == null || coupon.usedCount >= coupon.maxUses) {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                checkout = it.checkout.copy(appliedCoupon = null, statusMessage = "Coupon invalid or expired."),
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                checkout = it.checkout.copy(
                                    appliedCoupon = coupon,
                                    statusMessage = "Coupon ${coupon.code} applied!",
                                ),
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
                }
        }
    }

    fun logAbandonedCheckoutIfApplicable() {
        val checkout = _uiState.value.checkout
        val product = checkout.product ?: return
        val creatorId = product.creatorId ?: return
        if (checkout.buyerEmail.contains("@") && checkout.stage == PaymentFlowStage.AWAITING_GATEWAY) {
            viewModelScope.launch {
                repository.logAbandonedCart(
                    creatorId = creatorId,
                    productId = product.id,
                    buyerEmail = checkout.buyerEmail,
                    amount = checkout.totalAmount,
                    currency = product.currency,
                )
            }
        }
    }

    fun initiatePaystackCheckout(onLaunchUrl: (String) -> Unit) {
        val checkout = _uiState.value.checkout
        val product = checkout.product ?: return
        if (!_uiState.value.session.isLoggedIn) {
            _uiState.update { it.copy(errorBanner = "Please sign in to complete your secure checkout.") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    checkout = it.checkout.copy(
                        stage = PaymentFlowStage.INITIALIZING,
                        statusMessage = "Creating order & initializing Paystack gateway...",
                    )
                )
            }
            val upsellId = if (checkout.includeUpsell) checkout.upsellProduct?.id else null
            repository.initPayment(
                InitPaymentRequest(
                    productId = product.id,
                    upsellProductId = upsellId,
                    couponCode = checkout.appliedCoupon?.code,
                    affiliateCode = checkout.affiliateCode,
                    buyerName = checkout.buyerName,
                    buyerEmail = checkout.buyerEmail,
                    buyerPhone = checkout.buyerPhone,
                )
            ).onSuccess { res ->
                _uiState.update {
                    it.copy(
                        checkout = it.checkout.copy(
                            stage = PaymentFlowStage.AWAITING_GATEWAY,
                            reference = res.reference,
                            authorizationUrl = res.authorizationUrl,
                            statusMessage = "Complete payment in Paystack, then tap Verify Payment.",
                        )
                    )
                }
                if (res.authorizationUrl.startsWith("https://")) {
                    onLaunchUrl(res.authorizationUrl)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        checkout = it.checkout.copy(
                            stage = PaymentFlowStage.FAILED,
                            statusMessage = err.message ?: "Payment initialization failed.",
                        )
                    )
                }
            }
        }
    }

    fun verifyActivePayment(explicitRef: String? = null) {
        val ref = explicitRef ?: _uiState.value.checkout.reference
        if (ref.isBlank()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    checkout = it.checkout.copy(
                        stage = PaymentFlowStage.VERIFYING,
                        statusMessage = "Verifying payment with Paystack server...",
                    )
                )
            }
            repository.verifyPayment(ref)
                .onSuccess { res ->
                    if (res.verified) {
                        _uiState.update {
                            it.copy(
                                checkout = it.checkout.copy(
                                    stage = PaymentFlowStage.VERIFIED_PAID,
                                    statusMessage = "Payment verified! Digital access unlocked.",
                                    downloadUrl = res.downloadUrl,
                                    downloadFileName = res.fileName,
                                )
                            )
                        }
                        _uiState.value.currentProfile?.let { loadUserWorkspace(it) }
                    } else {
                        _uiState.update {
                            it.copy(
                                checkout = it.checkout.copy(
                                    stage = PaymentFlowStage.AWAITING_GATEWAY,
                                    statusMessage = res.message ?: "Payment not completed yet (${res.status}).",
                                )
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            checkout = it.checkout.copy(
                                stage = PaymentFlowStage.FAILED,
                                statusMessage = err.message ?: "Verification failed.",
                            )
                        )
                    }
                }
        }
    }

    fun fetchProtectedDownload(productId: String, onUrlReady: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            repository.getSignedDownloadUrl(productId)
                .onSuccess { res ->
                    _uiState.update { it.copy(isBusy = false) }
                    val url = res.downloadUrl
                    if (!url.isNullOrBlank()) {
                        onUrlReady(url)
                    } else {
                        _uiState.update { it.copy(errorBanner = "No downloadable file attached.") }
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
                }
        }
    }

    // --- Learning & Subscriptions ---

    fun toggleLessonComplete(lessonId: String, completed: Boolean, courseProductId: String) {
        val userId = _uiState.value.currentProfile?.id ?: return
        viewModelScope.launch {
            repository.setLessonCompleted(userId, lessonId, completed)
                .onSuccess {
                    val updatedProgress = repository.getLessonProgress(userId).getOrDefault(_uiState.value.lessonProgress)
                    _uiState.update { it.copy(lessonProgress = updatedProgress) }
                    val allLessons = _uiState.value.selectedCourseLessons.values.flatten()
                    if (allLessons.isNotEmpty()) {
                        val doneIds = updatedProgress.filter { it.completed }.map { it.lessonId }.toSet()
                        if (allLessons.all { it.id in doneIds }) {
                            val enrollment = _uiState.value.enrollments.firstOrNull { it.productId == courseProductId }
                            if (enrollment != null && enrollment.certificateCode == null) {
                                repository.issueCourseCertificate(enrollment.id).onSuccess { updatedEnroll ->
                                    _uiState.update { state ->
                                        state.copy(
                                            enrollments = state.enrollments.map { if (it.id == updatedEnroll.id) updatedEnroll else it },
                                            successBanner = "Course completed! Certificate ${updatedEnroll.certificateCode} issued.",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                .onFailure { err -> _uiState.update { it.copy(errorBanner = err.message) } }
        }
    }

    fun cancelSubscription(subscriptionId: String) {
        viewModelScope.launch {
            repository.cancelSubscription(subscriptionId)
                .onSuccess { updated ->
                    _uiState.update { state ->
                        state.copy(
                            subscriptions = state.subscriptions.map { if (it.id == updated.id) updated else it },
                            successBanner = "Subscription cancelled",
                        )
                    }
                }
                .onFailure { err -> _uiState.update { it.copy(errorBanner = err.message) } }
        }
    }

    // --- Affiliates & Payouts ---

    fun registerAsAffiliate(desiredCode: String, bank: String, account: String) {
        val userId = _uiState.value.currentProfile?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            repository.registerAffiliate(userId, desiredCode, bank, account)
                .onSuccess { aff ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            affiliateProfile = aff,
                            successBanner = "Affiliate application submitted (${aff.affiliateCode}). Pending admin approval.",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
                }
        }
    }

    fun requestPayout(payoutType: String, amount: Double, currency: String, bankDetails: String) {
        val userId = _uiState.value.currentProfile?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            repository.requestPayout(PayoutInsert(userId, payoutType, amount, currency, bankDetails))
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, successBanner = "Payout request submitted for verification.") }
                    _uiState.value.currentProfile?.let { loadUserWorkspace(it) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = err.message) }
                }
        }
    }

    // --- Marketing Tools & Notifications ---

    fun createCoupon(code: String, discountType: String, value: Double, currency: String, maxUses: Int) {
        val creatorId = _uiState.value.currentProfile?.id ?: return
        viewModelScope.launch {
            repository.createCoupon(
                CouponInsert(creatorId, code.trim().uppercase(), discountType, value, currency, maxUses)
            ).onSuccess {
                loadCreatorWorkspace(creatorId)
                _uiState.update { it.copy(successBanner = "Coupon $code created!") }
            }.onFailure { err -> _uiState.update { it.copy(errorBanner = err.message) } }
        }
    }

    fun toggleCoupon(couponId: String, active: Boolean) {
        val creatorId = _uiState.value.currentProfile?.id ?: return
        viewModelScope.launch {
            repository.toggleCoupon(couponId, active)
                .onSuccess { loadCreatorWorkspace(creatorId) }
        }
    }

    fun sendAbandonedCartReminder(cartId: String) {
        val creatorId = _uiState.value.currentProfile?.id ?: return
        viewModelScope.launch {
            repository.sendAbandonedCartReminder(cartId)
                .onSuccess {
                    loadCreatorWorkspace(creatorId)
                    _uiState.update { it.copy(successBanner = "Abandoned cart reminder marked sent.") }
                }
        }
    }

    fun createCampaign(title: String, subject: String, body: String) {
        val creatorId = _uiState.value.currentProfile?.id ?: return
        viewModelScope.launch {
            repository.createCampaign(CampaignInsert(creatorId, title.trim(), subject.trim(), body.trim()))
                .onSuccess {
                    loadCreatorWorkspace(creatorId)
                    _uiState.update { it.copy(successBanner = "Promotional campaign published!") }
                }
                .onFailure { err -> _uiState.update { it.copy(errorBanner = err.message) } }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            repository.markNotificationRead(id).onSuccess {
                _uiState.update { state ->
                    state.copy(notifications = state.notifications.map { if (it.id == id) it.copy(isRead = true) else it })
                }
            }
        }
    }

    fun requestRefund(orderId: String, reason: String) {
        val userId = _uiState.value.currentProfile?.id ?: return
        viewModelScope.launch {
            repository.createRefundRequest(RefundInsert(orderId, userId, reason.trim()))
                .onSuccess {
                    _uiState.update { it.copy(successBanner = "Refund request submitted to Admin.") }
                    _uiState.value.currentProfile?.let { loadUserWorkspace(it) }
                }
                .onFailure { err -> _uiState.update { it.copy(errorBanner = err.message) } }
        }
    }

    // --- Admin Actions ---

    fun adminToggleCreatorVerified(profile: UserProfile) {
        viewModelScope.launch {
            repository.updateProfile(profile.id, ProfileUpdate(isVerified = !profile.isVerified))
                .onSuccess {
                    loadAdminWorkspace()
                    _uiState.update { it.copy(successBanner = "Updated verification for @${profile.username}") }
                }
        }
    }

    fun adminToggleUserSuspended(profile: UserProfile) {
        viewModelScope.launch {
            repository.updateProfile(profile.id, ProfileUpdate(isSuspended = !profile.isSuspended))
                .onSuccess {
                    loadAdminWorkspace()
                    _uiState.update { it.copy(successBanner = "Updated status for @${profile.username}") }
                }
        }
    }

    fun adminModerateProduct(product: Product, newStatus: String) {
        viewModelScope.launch {
            repository.updateProduct(product.id, mapOf("status" to newStatus))
                .onSuccess {
                    loadAdminWorkspace()
                    refreshMarketplace()
                    _uiState.update { it.copy(successBanner = "${product.title} status set to $newStatus") }
                }
        }
    }

    fun adminUpdateAffiliateStatus(affiliateId: String, status: String) {
        viewModelScope.launch {
            repository.updateAffiliateStatus(affiliateId, status)
                .onSuccess {
                    loadAdminWorkspace()
                    _uiState.update { it.copy(successBanner = "Affiliate status set to $status") }
                }
        }
    }

    fun adminUpdatePayoutStatus(payoutId: String, status: String) {
        viewModelScope.launch {
            repository.updatePayoutStatus(payoutId, status)
                .onSuccess {
                    loadAdminWorkspace()
                    _uiState.update { it.copy(successBanner = "Payout marked $status") }
                }
        }
    }

    fun adminUpdateRefundStatus(refundId: String, status: String) {
        viewModelScope.launch {
            repository.updateRefundStatus(refundId, status)
                .onSuccess {
                    loadAdminWorkspace()
                    _uiState.update { it.copy(successBanner = "Refund $status") }
                }
        }
    }

    fun adminSavePlatformSettings(feePct: Double, paystackEnabled: Boolean, defaultCurrency: String) {
        viewModelScope.launch {
            repository.updatePlatformSettings(feePct, paystackEnabled, defaultCurrency)
                .onSuccess { updated ->
                    _uiState.update { it.copy(platformSettings = updated, successBanner = "Platform settings saved") }
                }
                .onFailure { err -> _uiState.update { it.copy(errorBanner = err.message) } }
        }
    }

    // --- Deep Link Handler ---

    fun handleDeepLink(uri: Uri) {
        when (uri.host) {
            "store" -> {
                val username = uri.pathSegments.firstOrNull().orEmpty()
                if (username.isNotBlank()) {
                    openStorefront(username)
                    _uiState.update { it.copy(pendingNavigationTarget = "store/$username") }
                }
            }
            "product" -> {
                val productId = uri.pathSegments.firstOrNull().orEmpty()
                val ref = uri.getQueryParameter("ref")
                if (productId.isNotBlank()) {
                    openProductDetail(productId, ref)
                    _uiState.update { it.copy(pendingNavigationTarget = "product/$productId") }
                }
            }
            "pay" -> {
                val reference = uri.getQueryParameter("reference") ?: uri.getQueryParameter("trxref")
                if (!reference.isNullOrBlank()) {
                    verifyActivePayment(reference)
                }
            }
        }
    }

    class Factory(
        private val repository: KoraRepository,
        private val sessionStorage: SessionStorage,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return KoraViewModel(repository, sessionStorage) as T
        }
    }
}
