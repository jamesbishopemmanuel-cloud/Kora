package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.core.AppConfig
import com.example.data.model.Product
import com.example.data.model.UserProfile
import com.example.ui.KoraUiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.KoraStatCard
import com.example.ui.components.KoraStatusBanner
import com.example.ui.components.SectionHeader
import com.example.ui.theme.*

@Composable
fun AffiliateScreen(
    uiState: KoraUiState,
    onOpenAuth: () -> Unit,
    onRegisterAffiliate: (code: String, bank: String, account: String) -> Unit,
    onRequestPayout: (amount: Double, currency: String, bankDetails: String) -> Unit,
    onDismissMessage: () -> Unit,
) {
    val context = LocalContext.current
    val aff = uiState.affiliateProfile
    var copiedMsg by remember { mutableStateOf<String?>(null) }

    if (uiState.currentProfile == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            EmptyStateView(
                title = "Affiliate Partner Network",
                description = "Sign in to promote digital products, generate unique referral links, and earn verified commissions.",
                actionLabel = "Sign In",
                onAction = onOpenAuth,
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(KoraSurface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            KoraStatusBanner(
                message = copiedMsg ?: uiState.errorBanner ?: uiState.successBanner,
                isError = uiState.errorBanner != null,
                onDismiss = { copiedMsg = null; onDismissMessage() },
            )
            Text("Affiliate Marketing", style = MaterialTheme.typography.headlineLarge, color = KoraInk)
        }

        if (aff == null) {
            item {
                var desiredCode by remember { mutableStateOf(uiState.currentProfile.username.uppercase()) }
                var bank by remember { mutableStateOf("") }
                var account by remember { mutableStateOf("") }
                Surface(color = KoraWhite, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, KoraOutline)) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Join the Kavora Affiliate Program", style = MaterialTheme.typography.titleLarge, color = KoraInk)
                        Text("Promote creator products and earn up to 50% verified commissions on every sale.", style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                        OutlinedTextField(value = desiredCode, onValueChange = { desiredCode = it.uppercase() }, label = { Text("Referral Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = bank, onValueChange = { bank = it }, label = { Text("Payout Bank Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = account, onValueChange = { account = it }, label = { Text("Bank Account Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                if (desiredCode.trim().length >= 3 && bank.isNotBlank() && account.isNotBlank()) {
                                    onRegisterAffiliate(desiredCode, bank, account)
                                }
                            },
                            enabled = !uiState.isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Apply as Affiliate", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            val totalEarned = uiState.affiliateCommissions.filter { it.status == "approved" || it.status == "paid" }.sumOf { it.amount }
            val paidOut = uiState.affiliatePayouts.filter { it.status != "rejected" }.sumOf { it.amount }
            val available = maxOf(0.0, totalEarned - paidOut)
            val currency = uiState.affiliateCommissions.firstOrNull()?.currency ?: "NGN"

            item {
                Surface(color = KoraPurpleSoft, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, KoraPurpleLight)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Referral Code: ${aff.affiliateCode}", style = MaterialTheme.typography.titleMedium, color = KoraPurplePrimary)
                            Text("Status: ${aff.status.uppercase()}", style = MaterialTheme.typography.labelSmall, color = if (aff.status == "approved") KoraEmerald else KoraAmber)
                        }
                        if (available > 0.0 && aff.status == "approved") {
                            Button(
                                onClick = {
                                    onRequestPayout(available, currency, "${aff.payoutBank} • ${aff.payoutAccount}")
                                },
                                shape = RoundedCornerShape(10.dp),
                            ) { Text("Withdraw") }
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KoraStatCard(
                        title = "Link Clicks",
                        value = "${uiState.affiliateClicks.size}",
                        subtitle = "Tracked referrals",
                        icon = Icons.Filled.AdsClick,
                        modifier = Modifier.weight(1f),
                    )
                    KoraStatCard(
                        title = "Commissions",
                        value = AppConfig.formatCurrency(totalEarned, currency),
                        subtitle = "${uiState.affiliateCommissions.size} conversions",
                        icon = Icons.Filled.MonetizationOn,
                        accent = KoraEmerald,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            SectionHeader(title = "Affiliate Product Marketplace", subtitle = "Copy referral links for any enabled product")
        }

        val affiliateProducts = uiState.marketplaceProducts.filter { it.affiliateEnabled }
        if (affiliateProducts.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No affiliate products published",
                    description = "Products with affiliate commissions enabled will appear here.",
                )
            }
        } else {
            items(affiliateProducts, key = { it.id }) { prod ->
                Surface(color = KoraWhite, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, KoraOutline)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(prod.title, style = MaterialTheme.typography.titleMedium, color = KoraInk)
                            Text(
                                "${AppConfig.formatCurrency(prod.price, prod.currency)} • ${prod.affiliateCommissionPct.toInt()}% commission",
                                style = MaterialTheme.typography.bodyMedium,
                                color = KoraEmerald,
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                val code = aff?.affiliateCode ?: "JOIN"
                                val link = "https://kora.app/product/${prod.id}?ref=$code"
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Referral Link", link))
                                copiedMsg = "Copied referral link: $link"
                            },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Link")
                        }
                    }
                }
            }
        }
    }
}

enum class AdminTab { ANALYTICS, USERS, MODERATION, PAYMENTS, AFFILIATES, CONFIG }

@Composable
fun AccountAndAdminScreen(
    uiState: KoraUiState,
    onOpenAuth: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenAffiliates: () -> Unit,
    onOpenStorefront: (String) -> Unit,
    onSaveAccountProfile: (String, String, String) -> Unit,
    onRecoverPassword: (String) -> Unit,
    onResendVerification: (String) -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onRefreshAccount: () -> Unit,
    onLogout: () -> Unit,
    onRefreshAdmin: () -> Unit,
    onToggleCreatorVerified: (UserProfile) -> Unit,
    onToggleUserSuspended: (UserProfile) -> Unit,
    onModerateProduct: (Product, String) -> Unit,
    onUpdateAffiliateStatus: (String, String) -> Unit,
    onUpdatePayoutStatus: (String, String) -> Unit,
    onUpdateRefundStatus: (String, String) -> Unit,
    onSavePlatformSettings: (feePct: Double, paystackEnabled: Boolean, defaultCurrency: String) -> Unit,
    onDismissMessage: () -> Unit,
) {
    val profile = uiState.currentProfile
    var adminTab by remember { mutableStateOf(AdminTab.ANALYTICS) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showPasswordResetDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(KoraSurface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            KoraStatusBanner(
                message = uiState.errorBanner ?: uiState.successBanner,
                isError = uiState.errorBanner != null,
                onDismiss = onDismissMessage,
            )
            Text("Account & Governance", style = MaterialTheme.typography.headlineLarge, color = KoraInk)
        }

        if (profile == null) {
            item {
                EmptyStateView(
                    title = "Not signed in",
                    description = "Sign in or create a free Kavora account to manage your storefront, purchases, and payouts.",
                    actionLabel = "Login / Sign Up",
                    onAction = onOpenAuth,
                )
            }
        } else {
            item {
                Surface(color = KoraWhite, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, KoraOutline)) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(color = KoraPurpleSoft, shape = RoundedCornerShape(50.dp), modifier = Modifier.size(58.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        (profile.fullName.ifBlank { profile.username }).firstOrNull()?.uppercase() ?: "K",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = KoraPurplePrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(profile.fullName.ifBlank { profile.username }, style = MaterialTheme.typography.titleLarge, color = KoraInk)
                                Text(profile.email, style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                                Text("@${profile.username}", style = MaterialTheme.typography.labelMedium, color = KoraPurplePrimary)
                            }
                            Surface(color = KoraPurpleLight, shape = RoundedCornerShape(99.dp)) {
                                Text(
                                    profile.role.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KoraPurplePrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(
                                    if (profile.isVerified) Icons.Filled.Verified else Icons.Filled.Info,
                                    contentDescription = null,
                                    tint = if (profile.isVerified) KoraEmerald else KoraAmber,
                                    modifier = Modifier.size(17.dp),
                                )
                                Text(
                                    if (profile.isVerified) "Verified account" else "Email verification pending",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (profile.isVerified) KoraEmerald else KoraAmber,
                                )
                            }
                            TextButton(onClick = onRefreshAccount, enabled = !uiState.isBusy) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Refresh")
                            }
                        }
                        OutlinedButton(
                            onClick = { showLogoutDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("logout_button").fillMaxWidth(),
                        ) {
                            Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KoraStatCard(
                        title = "Purchases",
                        value = "${uiState.buyerOrders.count { it.status == "paid" }}",
                        subtitle = "Paid orders",
                        icon = Icons.Filled.ShoppingBag,
                        modifier = Modifier.weight(1f),
                    )
                    KoraStatCard(
                        title = "Notifications",
                        value = "${uiState.notifications.count { !it.isRead }}",
                        subtitle = "Unread messages",
                        icon = Icons.Filled.Notifications,
                        accent = KoraPurplePrimary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item {
                Text("MY KAVORA", style = MaterialTheme.typography.labelLarge, color = KoraMutedInk)
            }
            item {
                AccountActionRow(
                    title = "Edit profile",
                    subtitle = "Update your display name and store information",
                    icon = Icons.Filled.Edit,
                    onClick = { showEditProfileDialog = true },
                )
            }
            item {
                AccountActionRow(
                    title = "My purchases & downloads",
                    subtitle = "Access products you have purchased",
                    icon = Icons.Filled.Inventory2,
                    onClick = onOpenLibrary,
                )
            }
            item {
                AccountActionRow(
                    title = "Creator Studio",
                    subtitle = "Manage products, sales and your creator profile",
                    icon = Icons.Filled.Dashboard,
                    onClick = onOpenStudio,
                )
            }
            item {
                AccountActionRow(
                    title = "My public store",
                    subtitle = "Preview your storefront and published products",
                    icon = Icons.Filled.Storefront,
                    onClick = { onOpenStorefront(profile.username) },
                )
            }
            item {
                AccountActionRow(
                    title = "Affiliate program",
                    subtitle = "Referral links, commissions and payouts",
                    icon = Icons.Filled.Campaign,
                    onClick = onOpenAffiliates,
                )
            }

            item {
                Text("SECURITY & PREFERENCES", style = MaterialTheme.typography.labelLarge, color = KoraMutedInk)
            }
            item {
                AccountActionRow(
                    title = "Reset password",
                    subtitle = "Receive a secure password-reset email",
                    icon = Icons.Filled.LockReset,
                    onClick = { showPasswordResetDialog = true },
                )
            }
            if (!profile.isVerified) {
                item {
                    AccountActionRow(
                        title = "Verify email address",
                        subtitle = "Send a new verification message to ${profile.email}",
                        icon = Icons.Filled.MarkEmailRead,
                        onClick = { onResendVerification(profile.email) },
                        enabled = !uiState.isBusy,
                    )
                }
            }

            if (uiState.notifications.isNotEmpty()) {
                item {
                    Text(
                        "RECENT NOTIFICATIONS",
                        style = MaterialTheme.typography.labelLarge,
                        color = KoraMutedInk,
                    )
                }
                items(uiState.notifications.take(5), key = { it.id }) { notification ->
                    Surface(
                        onClick = { if (!notification.isRead) onMarkNotificationRead(notification.id) },
                        color = if (notification.isRead) KoraWhite else KoraPurpleSoft,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, KoraOutline),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(notification.title, style = MaterialTheme.typography.titleSmall, color = KoraInk, modifier = Modifier.weight(1f))
                                if (!notification.isRead) {
                                    Surface(color = KoraPurplePrimary, shape = RoundedCornerShape(99.dp)) {
                                        Text("NEW", color = KoraWhite, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                    }
                                }
                            }
                            Text(notification.message, style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                        }
                    }
                }
            }

            if (profile.role == "admin") {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Administrator Dashboard", style = MaterialTheme.typography.headlineMedium, color = KoraInk)
                        IconButton(onClick = onRefreshAdmin) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh Admin Data")
                        }
                    }
                    ScrollableTabRow(
                        selectedTabIndex = AdminTab.entries.indexOf(adminTab),
                        containerColor = KoraWhite,
                    ) {
                        AdminTab.entries.forEach { tab ->
                            Tab(
                                selected = adminTab == tab,
                                onClick = { adminTab = tab },
                                text = { Text(tab.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                }

                when (adminTab) {
                    AdminTab.ANALYTICS -> {
                        item {
                            val totalGmv = uiState.adminTransactions.filter { it.status == "success" }.sumOf { it.amount }
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    KoraStatCard("Users", "${uiState.adminUsers.size}", "${uiState.adminUsers.count { it.role == "creator" }} creators", Icons.Filled.People, modifier = Modifier.weight(1f))
                                    KoraStatCard("Products", "${uiState.adminProducts.size}", "${uiState.adminProducts.count { it.status == "published" }} live", Icons.Filled.Inventory, modifier = Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    KoraStatCard("Orders", "${uiState.adminOrders.size}", "${uiState.adminOrders.count { it.status == "paid" }} paid", Icons.Filled.ReceiptLong, modifier = Modifier.weight(1f))
                                    KoraStatCard("Verified GMV", AppConfig.formatCurrency(totalGmv, uiState.platformSettings.defaultCurrency), "Live gateway ledger", Icons.Filled.Analytics, accent = KoraEmerald, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    AdminTab.USERS -> {
                        items(uiState.adminUsers, key = { it.id }) { u ->
                            Surface(color = KoraWhite, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, KoraOutline)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${u.fullName} (@${u.username})", style = MaterialTheme.typography.titleMedium)
                                        Text("${u.role} • ${if (u.isVerified) "Verified" else "Unverified"} • ${if (u.isSuspended) "SUSPENDED" else "Active"}", style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (u.role == "creator") {
                                            OutlinedButton(onClick = { onToggleCreatorVerified(u) }) {
                                                Text(if (u.isVerified) "Unverify" else "Verify")
                                            }
                                        }
                                        TextButton(onClick = { onToggleUserSuspended(u) }) {
                                            Text(if (u.isSuspended) "Restore" else "Suspend", color = KoraRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    AdminTab.MODERATION -> {
                        items(uiState.adminProducts, key = { it.id }) { prod ->
                            Surface(color = KoraWhite, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, KoraOutline)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(prod.title, style = MaterialTheme.typography.titleMedium)
                                        Text("${prod.status.uppercase()} • ${AppConfig.formatCurrency(prod.price, prod.currency)}", style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(onClick = { onModerateProduct(prod, "published") }) { Text("Approve") }
                                        TextButton(onClick = { onModerateProduct(prod, "flagged") }) { Text("Flag", color = KoraRed) }
                                    }
                                }
                            }
                        }
                    }
                    AdminTab.PAYMENTS -> {
                        items(uiState.adminTransactions, key = { it.id }) { txn ->
                            Surface(color = KoraWhite, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, KoraOutline)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text(txn.reference, style = MaterialTheme.typography.labelSmall, color = KoraPurplePrimary)
                                        Text("${txn.gateway} • ${txn.status.uppercase()}", style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Text(AppConfig.formatCurrency(txn.amount, txn.currency), style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                        items(uiState.adminRefunds, key = { it.id }) { ref ->
                            Surface(color = KoraWhite, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, KoraOutline)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Refund Request • ${ref.status.uppercase()}", style = MaterialTheme.typography.titleMedium)
                                        Text(ref.reason, style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                                    }
                                    if (ref.status == "pending") {
                                        Row {
                                            TextButton(onClick = { onUpdateRefundStatus(ref.id, "approved") }) { Text("Approve") }
                                            TextButton(onClick = { onUpdateRefundStatus(ref.id, "rejected") }) { Text("Reject", color = KoraRed) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    AdminTab.AFFILIATES -> {
                        items(uiState.adminAffiliates, key = { it.id }) { a ->
                            Surface(color = KoraWhite, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, KoraOutline)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("Code: ${a.affiliateCode}", style = MaterialTheme.typography.titleMedium)
                                        Text("Status: ${a.status.uppercase()} • ${a.payoutBank}", style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                                    }
                                    if (a.status == "pending") {
                                        Row {
                                            OutlinedButton(onClick = { onUpdateAffiliateStatus(a.id, "approved") }) { Text("Approve") }
                                            TextButton(onClick = { onUpdateAffiliateStatus(a.id, "rejected") }) { Text("Reject", color = KoraRed) }
                                        }
                                    }
                                }
                            }
                        }
                        items(uiState.adminPayouts, key = { it.id }) { p ->
                            Surface(color = KoraWhite, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, KoraOutline)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${p.payoutType.uppercase()} Payout • ${AppConfig.formatCurrency(p.amount, p.currency)}", style = MaterialTheme.typography.titleMedium)
                                        Text("${p.bankDetails} • ${p.status.uppercase()}", style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                                    }
                                    if (p.status == "pending") {
                                        Button(onClick = { onUpdatePayoutStatus(p.id, "paid") }) { Text("Mark Paid") }
                                    }
                                }
                            }
                        }
                    }
                    AdminTab.CONFIG -> {
                        item {
                            var feeText by remember(uiState.platformSettings) { mutableStateOf(uiState.platformSettings.platformFeePct.toString()) }
                            var paystackOn by remember(uiState.platformSettings) { mutableStateOf(uiState.platformSettings.paystackEnabled) }
                            var defCurr by remember(uiState.platformSettings) { mutableStateOf(uiState.platformSettings.defaultCurrency) }
                            Surface(color = KoraWhite, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, KoraOutline)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Platform Configuration", style = MaterialTheme.typography.titleLarge)
                                    OutlinedTextField(value = feeText, onValueChange = { feeText = it }, label = { Text("Platform Fee %") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = defCurr, onValueChange = { defCurr = it.uppercase() }, label = { Text("Default Currency") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Paystack Gateway Enabled")
                                        Switch(checked = paystackOn, onCheckedChange = { paystackOn = it })
                                    }
                                    Button(
                                        onClick = {
                                            val fee = feeText.toDoubleOrNull() ?: 4.0
                                            onSavePlatformSettings(fee, paystackOn, defCurr)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                    ) { Text("Save Configuration") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showEditProfileDialog && profile != null) {
        var fullName by remember(profile.id) { mutableStateOf(profile.fullName) }
        var storeName by remember(profile.id) { mutableStateOf(profile.storeName.orEmpty()) }
        var storeDescription by remember(profile.id) { mutableStateOf(profile.storeDescription.orEmpty()) }
        AlertDialog(
            onDismissRequest = { if (!uiState.isBusy) showEditProfileDialog = false },
            title = { Text("Edit profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Full name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it },
                        label = { Text("Store name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = storeDescription,
                        onValueChange = { storeDescription = it },
                        label = { Text("Store description") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Your email and store handle cannot be changed here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = KoraMutedInk,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !uiState.isBusy && fullName.isNotBlank(),
                    onClick = {
                        onSaveAccountProfile(fullName, storeName, storeDescription)
                        showEditProfileDialog = false
                    },
                ) { Text(if (uiState.isBusy) "Saving..." else "Save changes") }
            },
            dismissButton = {
                TextButton(
                    enabled = !uiState.isBusy,
                    onClick = { showEditProfileDialog = false },
                ) { Text("Cancel") }
            },
        )
    }

    if (showPasswordResetDialog && profile != null) {
        AlertDialog(
            onDismissRequest = { showPasswordResetDialog = false },
            title = { Text("Reset your password?") },
            text = { Text("Kavora will request a secure password-reset email for ${profile.email}.") },
            confirmButton = {
                TextButton(onClick = {
                    showPasswordResetDialog = false
                    onRecoverPassword(profile.email)
                }) { Text("Send email") }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordResetDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Sign out of Kavora?") },
            text = { Text("You can sign in again at any time.") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutDialog = false
                    onLogout()
                }) { Text("Sign Out") }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) { Text("Cancel") }
            },
        )
    }

}

@Composable
private fun AccountActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = KoraWhite,
        shape = RoundedCornerShape(15.dp),
        border = BorderStroke(1.dp, KoraOutline),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(color = KoraPurpleSoft, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(42.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = KoraPurplePrimary)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = KoraInk)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = KoraMutedInk)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = KoraMutedInk)
        }
    }
}
