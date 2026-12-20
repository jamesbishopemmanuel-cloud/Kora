package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.AppConfig
import com.example.data.model.Product
import com.example.ui.KoraUiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.KoraStatusBanner
import com.example.ui.components.ProductMarketplaceCard
import com.example.ui.theme.*

@Composable
fun StorefrontScreen(
    uiState: KoraUiState,
    username: String,
    onBack: () -> Unit,
    onSelectProduct: (Product) -> Unit,
    onDismissMessage: () -> Unit,
) {
    val creator = uiState.storefrontCreator
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    var copiedMessage by remember { mutableStateOf<String?>(null) }

    val filtered = remember(uiState.storefrontProducts, search, category) {
        uiState.storefrontProducts.filter { p ->
            (category == "All" || p.category.equals(category, ignoreCase = true)) &&
                (search.isBlank() || p.title.contains(search, ignoreCase = true))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(KoraSurface),
        contentPadding = PaddingValues(bottom = 36.dp),
    ) {
        item {
            Surface(color = KoraWhite, shadowElevation = 2.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Kavora • Storefront /$username",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoraPurplePrimary,
                    )
                    IconButton(
                        onClick = {
                            val link = "${AppConfig.publicSiteBaseUrl}/#/store/$username"
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Storefront URL", link))
                            copiedMessage = "Copied $link"
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share storefront")
                    }
                }
            }
        }

        item {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                KoraStatusBanner(
                    message = copiedMessage ?: uiState.errorBanner,
                    isError = uiState.errorBanner != null,
                    onDismiss = { copiedMessage = null; onDismissMessage() },
                )

                if (uiState.isBusy && creator == null) {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (creator != null) {
                    Surface(
                        color = KoraWhite,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, KoraOutline),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                if (!creator.avatarUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = creator.avatarUrl,
                                        contentDescription = creator.storeName ?: creator.fullName,
                                        modifier = Modifier.size(64.dp).clip(CircleShape),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_creator_spotlight),
                                        contentDescription = creator.fullName,
                                        modifier = Modifier.size(64.dp).clip(CircleShape),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = creator.storeName ?: creator.fullName,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = KoraInk,
                                        )
                                        if (creator.isVerified) {
                                            Icon(Icons.Filled.Verified, contentDescription = "Verified Creator", tint = KoraPurpleAccent)
                                        }
                                    }
                                    Text("@${creator.username}", style = MaterialTheme.typography.labelMedium, color = KoraPurplePrimary)
                                }
                            }
                            Text(
                                text = creator.storeDescription ?: "Digital products, templates, and courses on Kavora.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = KoraMutedInk,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search this storefront...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppConfig.categories.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) },
                            )
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty() && !uiState.isBusy) {
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    EmptyStateView(
                        title = "No listings match",
                        description = "This storefront has no published products matching your current filter.",
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { product ->
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    ProductMarketplaceCard(
                        product = product,
                        creatorHandle = creator?.username,
                        onClick = { onSelectProduct(product) },
                    )
                }
            }
        }
    }
}

@Composable
fun ProductDetailScreen(
    uiState: KoraUiState,
    onBack: () -> Unit,
    onBuyNow: (Product) -> Unit,
    onOpenStorefront: (String) -> Unit,
    onSubmitReview: (productId: String, rating: Int, comment: String) -> Unit,
    onDismissMessage: () -> Unit,
) {
    val product = uiState.selectedProduct
    val context = LocalContext.current
    var ratingInput by remember { mutableIntStateOf(5) }
    var reviewComment by remember { mutableStateOf("") }
    var localNotice by remember { mutableStateOf<String?>(null) }

    val creator = remember(product, uiState.creators) {
        product?.let { p -> uiState.creators.firstOrNull { it.id == p.creatorId } }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(KoraWhite),
        contentPadding = PaddingValues(bottom = 100.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Product Landing Page", style = MaterialTheme.typography.titleMedium, color = KoraInk)
                if (product != null) {
                    IconButton(
                        onClick = {
                            val ref = uiState.affiliateProfile?.takeIf { it.status == "approved" }?.affiliateCode
                            val shareLink = if (ref != null) {
                                "${AppConfig.publicSiteBaseUrl}/#/product/${product.id}?ref=$ref"
                            } else {
                                "${AppConfig.publicSiteBaseUrl}/#/product/${product.id}"
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Check out ${product.title} on Kavora: $shareLink")
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Product"))
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share product link")
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }
        }

        if (product == null) {
            item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else {
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    KoraStatusBanner(
                        message = localNotice ?: uiState.errorBanner ?: uiState.successBanner,
                        isError = uiState.errorBanner != null,
                        onDismiss = { localNotice = null; onDismissMessage() },
                    )

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, KoraOutline),
                    ) {
                        if (!product.coverImageUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = product.coverImageUrl,
                                contentDescription = product.title,
                                modifier = Modifier.fillMaxWidth().height(230.dp),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_digital_bundle),
                                contentDescription = product.title,
                                modifier = Modifier.fillMaxWidth().height(230.dp),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(
                            onClick = {},
                            label = { Text(AppConfig.productTypeLabel(product.productType)) },
                        )
                        AssistChip(
                            onClick = {},
                            label = { Text(product.category) },
                        )
                        if (product.affiliateEnabled) {
                            AssistChip(
                                onClick = {
                                    val affCode = uiState.affiliateProfile?.takeIf { it.status == "approved" }?.affiliateCode
                                    if (affCode != null) {
                                        val link = "${AppConfig.publicSiteBaseUrl}/#/product/${product.id}?ref=$affCode"
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Affiliate Link", link))
                                        localNotice = "Copied affiliate link: $link"
                                    } else {
                                        localNotice = "Join the Affiliates tab to earn ${product.affiliateCommissionPct.toInt()}% commission."
                                    }
                                },
                                label = { Text("Earn ${product.affiliateCommissionPct.toInt()}% Affiliate") },
                                leadingIcon = { Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            )
                        }
                    }

                    if (!product.heroTagline.isNullOrBlank()) {
                        Text(product.heroTagline, style = MaterialTheme.typography.labelLarge, color = KoraPurpleAccent)
                    }
                    Text(product.title, style = MaterialTheme.typography.headlineLarge, color = KoraInk)

                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = AppConfig.formatCurrency(product.price, product.currency),
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = KoraPurplePrimary,
                        )
                        if (product.compareAtPrice != null && product.compareAtPrice > product.price) {
                            Text(
                                text = AppConfig.formatCurrency(product.compareAtPrice, product.currency),
                                style = MaterialTheme.typography.titleMedium.copy(textDecoration = TextDecoration.LineThrough),
                                color = KoraSubtleInk,
                            )
                        }
                        if (product.productType == "subscription" && !product.billingInterval.isNullOrBlank()) {
                            Text("/ ${product.billingInterval}", style = MaterialTheme.typography.bodyLarge, color = KoraMutedInk)
                        }
                    }

                    if (creator != null) {
                        Surface(
                            onClick = { onOpenStorefront(creator.username) },
                            color = KoraPurpleSoft,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(creator.storeName ?: creator.fullName, style = MaterialTheme.typography.titleMedium, color = KoraInk)
                                    Text("Visit storefront @${creator.username}", style = MaterialTheme.typography.bodyMedium, color = KoraPurplePrimary)
                                }
                                Icon(Icons.Filled.Storefront, contentDescription = null, tint = KoraPurplePrimary)
                            }
                        }
                    }

                    if (product.productType == "ticket" && (!product.eventDate.isNullOrBlank() || !product.eventVenue.isNullOrBlank())) {
                        Surface(
                            color = KoraSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, KoraOutline),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Event Ticket Details", style = MaterialTheme.typography.titleMedium, color = KoraInk)
                                if (!product.eventDate.isNullOrBlank()) Text("Date: ${product.eventDate}", style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                                if (!product.eventVenue.isNullOrBlank()) Text("Venue: ${product.eventVenue}", style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                            }
                        }
                    }

                    Text("About this product", style = MaterialTheme.typography.titleLarge, color = KoraInk)
                    Text(product.description, style = MaterialTheme.typography.bodyLarge, color = KoraMutedInk)

                    Button(
                        onClick = { onBuyNow(product) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("buy_now_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.ShoppingCartCheckout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Buy Now • ${AppConfig.formatCurrency(product.price, product.currency)}",
                            style = MaterialTheme.typography.titleMedium.copy(color = KoraWhite),
                        )
                    }

                    // Course curriculum preview
                    if (product.productType == "course" && uiState.selectedCourseModules.isNotEmpty()) {
                        HorizontalDivider(color = KoraOutline)
                        Text("Course Curriculum", style = MaterialTheme.typography.titleLarge, color = KoraInk)
                        uiState.selectedCourseModules.forEach { module ->
                            val lessons = uiState.selectedCourseLessons[module.id].orEmpty()
                            Surface(
                                color = KoraSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, KoraOutline),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(module.title, style = MaterialTheme.typography.titleMedium, color = KoraInk)
                                    lessons.forEach { lesson ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("• ${lesson.title}", style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                                            Text(
                                                text = if (lesson.isFreePreview) "Preview • ${lesson.durationMinutes}m" else "${lesson.durationMinutes}m",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (lesson.isFreePreview) KoraEmerald else KoraSubtleInk,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = KoraOutline)

                    // Customer Reviews
                    Text("Customer Reviews (${uiState.selectedProductReviews.size})", style = MaterialTheme.typography.titleLarge, color = KoraInk)
                    if (uiState.currentProfile != null) {
                        Surface(
                            color = KoraSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, KoraOutline),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Leave a Review", style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    (1..5).forEach { star ->
                                        IconButton(onClick = { ratingInput = star }) {
                                            Icon(
                                                if (star <= ratingInput) Icons.Filled.Star else Icons.Filled.StarOutline,
                                                contentDescription = "$star stars",
                                                tint = KoraAmber,
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = reviewComment,
                                    onValueChange = { reviewComment = it },
                                    label = { Text("Share your feedback") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Button(
                                    onClick = {
                                        if (reviewComment.trim().length >= 3) {
                                            onSubmitReview(product.id, ratingInput, reviewComment)
                                            reviewComment = ""
                                        }
                                    },
                                    enabled = !uiState.isBusy && reviewComment.trim().length >= 3,
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Post Review")
                                }
                            }
                        }
                    }

                    uiState.selectedProductReviews.forEach { review ->
                        Surface(
                            color = KoraWhite,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, KoraOutline),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(review.reviewerName, style = MaterialTheme.typography.titleMedium, color = KoraInk)
                                    Text("★ ${review.rating}/5", style = MaterialTheme.typography.labelLarge, color = KoraAmber)
                                }
                                Text(review.comment, style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                            }
                        }
                    }
                }
            }
        }
    }
}
