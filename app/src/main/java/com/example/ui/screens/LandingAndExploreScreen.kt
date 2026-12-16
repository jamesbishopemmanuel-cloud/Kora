package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppConfig
import com.example.data.model.Product
import com.example.data.model.UserProfile
import com.example.ui.KoraUiState
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun LandingAndExploreScreen(
    uiState: KoraUiState,
    isExpandedWidth: Boolean,
    onOpenAuth: (AuthMode) -> Unit,
    onOpenProduct: (Product) -> Unit,
    onOpenStorefront: (String) -> Unit,
    onOpenStudio: () -> Unit,
    onRefreshMarketplace: () -> Unit,
    onDismissMessage: () -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var expandedFaqIndex by remember { mutableStateOf<Int?>(0) }

    val creatorHandleMap = remember(uiState.creators) {
        uiState.creators.associate { it.id to it.username }
    }

    val filteredProducts = remember(uiState.marketplaceProducts, searchQuery, selectedCategory) {
        uiState.marketplaceProducts.filter { product ->
            val matchesCategory = selectedCategory == "All" ||
                product.category.equals(selectedCategory, ignoreCase = true)
            val matchesQuery = searchQuery.isBlank() ||
                product.title.contains(searchQuery, ignoreCase = true) ||
                product.description.contains(searchQuery, ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(KoraWhite),
        contentPadding = PaddingValues(bottom = 48.dp),
    ) {
        // 1. Top Navigation Bar
        item {
            Surface(
                color = KoraWhite,
                tonalElevation = 1.dp,
                shadowElevation = 2.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        KoraBrandLogo(compact = !isExpandedWidth)
                        if (uiState.currentProfile != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onOpenStudio,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("nav_studio_button"),
                                ) {
                                    Icon(Icons.Filled.Dashboard, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Studio")
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onOpenAuth(AuthMode.LOGIN) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("nav_login_button"),
                                ) {
                                    Text("Login")
                                }
                                Button(
                                    onClick = { onOpenAuth(AuthMode.SIGNUP) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("nav_signup_button"),
                                ) {
                                    Text("Sign Up")
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    // Quick jump links: Features, Pricing, Explore, FAQ
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AssistChip(
                            onClick = { scope.launch { listState.animateScrollToItem(2) } },
                            label = { Text("Explore") },
                            leadingIcon = { Icon(Icons.Filled.Explore, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                        AssistChip(
                            onClick = { scope.launch { listState.animateScrollToItem(4) } },
                            label = { Text("Features") },
                            leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                        AssistChip(
                            onClick = { scope.launch { listState.animateScrollToItem(5) } },
                            label = { Text("Pricing") },
                            leadingIcon = { Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                        AssistChip(
                            onClick = { scope.launch { listState.animateScrollToItem(6) } },
                            label = { Text("FAQ") },
                            leadingIcon = { Icon(Icons.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                    }
                }
            }
        }

        // 2. Hero & Status Banners
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(KoraPurpleSoft, KoraWhite))
                    )
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(modifier = Modifier.widthIn(max = 1040.dp).fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        KoraStatusBanner(
                            message = uiState.errorBanner ?: uiState.successBanner,
                            isError = uiState.errorBanner != null,
                            onDismiss = onDismissMessage,
                        )
                        if (!uiState.isSupabaseConfigured) {
                            ConfigNoticeCard()
                        }

                        Surface(
                            color = KoraPurpleLight,
                            shape = RoundedCornerShape(99.dp),
                        ) {
                            Text(
                                text = "NGN • USD • GBP • GHS • KES • EUR",
                                style = MaterialTheme.typography.labelSmall,
                                color = KoraPurplePrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }

                        Text(
                            text = "Your ideas deserve a storefront.",
                            style = MaterialTheme.typography.displayLarge,
                            color = KoraInk,
                        )
                        Text(
                            text = "Create your digital store, publish products, and reach customers in one place. Sell ebooks, courses, templates, audio, and memberships with a simple storefront built for your business.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = KoraMutedInk,
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Button(
                                onClick = {
                                    if (uiState.currentProfile != null) onOpenStudio() else onOpenAuth(AuthMode.SIGNUP)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("get_started_button"),
                            ) {
                                Text(
                                    text = if (uiState.currentProfile != null) "Open Creator Studio" else "Get Started Free",
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            OutlinedButton(
                                onClick = { scope.launch { listState.animateScrollToItem(2) } },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(52.dp),
                            ) {
                                Text("Explore")
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, KoraOutline),
                            shadowElevation = 4.dp,
                            color = KoraWhite,
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_hero_banner),
                                contentDescription = "Kora Creator Commerce Platform overview",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isExpandedWidth) 300.dp else 200.dp),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
            }
        }

        // 3. Explore Marketplace & Product Showcase
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SectionHeader(
                    title = "Discover digital products",
                    subtitle = "Explore ebooks, courses, templates, and downloads from independent creators",
                    actionLabel = "Refresh",
                    onAction = onRefreshMarketplace,
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search ebooks, courses, templates, and more...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("explore_search_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppConfig.categories.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category) },
                        )
                    }
                }

                // Creator Storefronts Strip
                if (uiState.creators.isNotEmpty()) {
                    Text("Featured Storefronts", style = MaterialTheme.typography.titleMedium, color = KoraInk)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        uiState.creators.forEach { creator ->
                            CreatorChipCard(
                                creator = creator,
                                onClick = { onOpenStorefront(creator.username) },
                            )
                        }
                    }
                }

                if (uiState.isInitialLoading) {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = KoraPurplePrimary)
                    }
                } else if (filteredProducts.isEmpty()) {
                    EmptyStateView(
                        title = "Your next favourite download is waiting",
                        description = if (!uiState.isSupabaseConfigured) {
                            "Connect your Supabase project in AI Studio Secrets to browse and sell live products."
                        } else {
                            "Explore published digital products or open your Studio to create your first listing."
                        },
                        actionLabel = if (uiState.currentProfile != null) "Create Product" else "Get Started Free",
                        onAction = {
                            if (uiState.currentProfile != null) onOpenStudio() else onOpenAuth(AuthMode.SIGNUP)
                        },
                    )
                } else {
                    val chunkSize = if (isExpandedWidth) 2 else 1
                    filteredProducts.chunked(chunkSize).forEach { rowProducts ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            rowProducts.forEach { product ->
                                ProductMarketplaceCard(
                                    product = product,
                                    creatorHandle = creatorHandleMap[product.creatorId],
                                    onClick = { onOpenProduct(product) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (chunkSize == 2 && rowProducts.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // 4. Creator Testimonials
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KoraSurface)
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SectionHeader(
                    title = "Loved by independent creators",
                    subtitle = "Writers, educators, and software makers across Africa and globally",
                )
                Surface(
                    color = KoraWhite,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, KoraOutline),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_creator_spotlight),
                            contentDescription = "Creator spotlight portrait",
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "\"Moving our design kits and video courses to Kora doubled our international checkout conversion with NGN bank transfer and USD cards side by side.\"",
                                style = MaterialTheme.typography.bodyLarge,
                                color = KoraInk,
                            )
                            Text(
                                text = "Amara Okafor • Product Designer & Course Creator",
                                style = MaterialTheme.typography.labelMedium,
                                color = KoraPurplePrimary,
                            )
                        }
                    }
                }
            }
        }

        // 5. Features Overview
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SectionHeader(
                    title = "Everything you need to monetize",
                    subtitle = "Built for digital downloads, courses, events, and affiliate growth",
                )
                val features = listOf(
                    Triple(Icons.Filled.Bolt, "Instant Digital Delivery", "Protected PDF, EPUB, audio & ZIP assets unlocked via signed links only after verified payment."),
                    Triple(Icons.Filled.Public, "Nigerian & Global Payments", "Paystack-verified Card, Bank Transfer, and USSD in NGN alongside USD, GBP, GHS, KES, and EUR."),
                    Triple(Icons.Filled.School, "Courses & Certificates", "Modular video lessons, student progress tracking, and verifiable completion certificates."),
                    Triple(Icons.Filled.Campaign, "Built-In Affiliate Engine", "Custom commission rates, referral links, click tracking, and admin-verified payouts."),
                    Triple(Icons.Filled.LocalOffer, "Coupons & Cart Recovery", "Percentage/fixed promo codes, upsells, cross-selling, and abandoned cart reminders."),
                    Triple(Icons.Filled.Storefront, "Custom Storefront URL", "Every creator automatically gets kora.app/store/username with search, categories, and reviews."),
                )
                features.chunked(if (isExpandedWidth) 2 else 1).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        row.forEach { (icon, title, desc) ->
                            FeatureCard(icon = icon, title = title, description = desc, modifier = Modifier.weight(1f))
                        }
                        if (isExpandedWidth && row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // 6. Pricing Section
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KoraPurpleSoft)
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SectionHeader(
                    title = "Transparent SaaS Pricing",
                    subtitle = "Start free with zero monthly fees — scale as your store grows",
                )
                PricingCard(
                    tier = "Starter",
                    price = "Free",
                    fee = "4% + gateway fee per verified sale",
                    perks = listOf("Unlimited digital products & ebooks", "Automatic kora.app/store/username", "Paystack NGN & global multi-currency"),
                    highlighted = false,
                    onSelect = { onOpenAuth(AuthMode.SIGNUP) },
                )
                PricingCard(
                    tier = "Pro Creator",
                    price = "$15 / mo",
                    fee = "2% platform fee • Priority payouts",
                    perks = listOf("Courses, modules & certificates", "Affiliate network & coupons", "Abandoned cart reminders & campaigns"),
                    highlighted = true,
                    onSelect = { onOpenAuth(AuthMode.SIGNUP) },
                )
            }
        }

        // 7. FAQ Accordion
        item {
            val faqs = listOf(
                "How do Nigerian & international buyers pay?" to "Checkout initializes a real Paystack transaction supporting Nigerian Cards, Bank Transfer, USSD, and international Visa/Mastercard in NGN, USD, GBP, GHS, KES, and EUR.",
                "How are private digital files protected?" to "Ebooks, audio, and templates live in a private Supabase Storage bucket. Short-lived signed download URLs are generated server-side only after verifying a paid order.",
                "How does the affiliate program work?" to "Creators enable affiliate commissions per product (e.g. 15–30%). Approved affiliates share referral links (?ref=CODE) and earn verified commissions when orders clear.",
                "Can I run both video courses and memberships?" to "Yes. Create structured modules and lessons with student progress tracking, automatic enrollment upon purchase, recurring memberships, and completion certificates.",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionHeader(title = "Frequently Asked Questions")
                faqs.forEachIndexed { idx, (q, a) ->
                    val expanded = expandedFaqIndex == idx
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedFaqIndex = if (expanded) null else idx },
                        color = KoraWhite,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, if (expanded) KoraPurpleAccent else KoraOutline),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(q, style = MaterialTheme.typography.titleMedium, color = KoraInk, modifier = Modifier.weight(1f))
                                Icon(
                                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (expanded) "Collapse" else "Expand",
                                    tint = KoraPurplePrimary,
                                )
                            }
                            AnimatedVisibility(visible = expanded) {
                                Text(
                                    text = a,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = KoraMutedInk,
                                    modifier = Modifier.padding(top = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 8. Footer with Social Links
        item {
            Surface(
                color = KoraInk,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Kora Commerce", style = MaterialTheme.typography.titleLarge, color = KoraWhite)
                    Text(
                        "Empowering digital creators, educators, and communities worldwide.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KoraWhite.copy(alpha = 0.72f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            "X / Twitter" to "https://x.com",
                            "Instagram" to "https://instagram.com",
                            "YouTube" to "https://youtube.com",
                            "LinkedIn" to "https://linkedin.com",
                        ).forEach { (label, url) ->
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                },
                                border = BorderStroke(1.dp, KoraWhite.copy(alpha = 0.28f)),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(label, color = KoraWhite, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Text(
                        "© 2026 Kora Digital Commerce Platform",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoraWhite.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CreatorChipCard(
    creator: UserProfile,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .clickable(onClick = onClick)
            .widthIn(min = 180.dp, max = 230.dp),
        color = KoraWhite,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, KoraOutline),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(KoraPurpleLight),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = (creator.storeName ?: creator.fullName).take(1).uppercase().ifBlank { "K" },
                    style = MaterialTheme.typography.titleMedium,
                    color = KoraPurplePrimary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = creator.storeName ?: creator.fullName.ifBlank { creator.username },
                        style = MaterialTheme.typography.labelLarge,
                        color = KoraInk,
                        maxLines = 1,
                    )
                    if (creator.isVerified) {
                        Icon(Icons.Filled.Verified, contentDescription = "Verified", tint = KoraPurpleAccent, modifier = Modifier.size(14.dp))
                    }
                }
                Text(
                    text = "@${creator.username}",
                    style = MaterialTheme.typography.labelMedium,
                    color = KoraSubtleInk,
                )
            }
        }
    }
}

@Composable
private fun FeatureCard(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = KoraWhite,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, KoraOutline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(KoraPurpleSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = title, tint = KoraPurplePrimary)
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = KoraInk)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
        }
    }
}

@Composable
private fun PricingCard(
    tier: String,
    price: String,
    fee: String,
    perks: List<String>,
    highlighted: Boolean,
    onSelect: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = KoraWhite,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(if (highlighted) 2.dp else 1.dp, if (highlighted) KoraPurplePrimary else KoraOutline),
        shadowElevation = if (highlighted) 4.dp else 1.dp,
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tier, style = MaterialTheme.typography.titleLarge, color = KoraInk)
                if (highlighted) {
                    Surface(color = KoraPurplePrimary, shape = RoundedCornerShape(99.dp)) {
                        Text(
                            "MOST POPULAR",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoraWhite,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Text(price, style = MaterialTheme.typography.displayLarge, color = KoraPurplePrimary)
            Text(fee, style = MaterialTheme.typography.labelMedium, color = KoraSubtleInk)
            perks.forEach { perk ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = KoraEmerald, modifier = Modifier.size(18.dp))
                    Text(perk, style = MaterialTheme.typography.bodyMedium, color = KoraInk)
                }
            }
            Button(
                onClick = onSelect,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Start with $tier")
            }
        }
    }
}
