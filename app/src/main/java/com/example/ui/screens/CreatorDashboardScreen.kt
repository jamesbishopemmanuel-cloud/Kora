package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import com.example.core.AppConfig
import com.example.data.model.Product
import com.example.ui.KoraUiState
import com.example.ui.components.*
import com.example.ui.theme.*

enum class CreatorTab { OVERVIEW, PRODUCTS, MARKETING, SETTINGS }

@Composable
fun CreatorDashboardScreen(
    uiState: KoraUiState,
    isExpandedWidth: Boolean,
    onCreateProduct: () -> Unit,
    onEditProduct: (Product) -> Unit,
    onOpenCourseBuilder: (Product) -> Unit,
    onToggleProductStatus: (Product) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onOpenStorefront: (String) -> Unit,
    onRequestPayout: (amount: Double, currency: String, bankDetails: String) -> Unit,
    onCreateCoupon: (code: String, type: String, value: Double, currency: String, maxUses: Int) -> Unit,
    onToggleCoupon: (id: String, active: Boolean) -> Unit,
    onSendCartReminder: (id: String) -> Unit,
    onCreateCampaign: (title: String, subject: String, body: String) -> Unit,
    onSaveProfile: (fullName: String, storeName: String, storeDesc: String, bankName: String, acctNum: String, acctName: String, avatarUri: Uri?) -> Unit,
    onSwitchToCreator: () -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onRefresh: () -> Unit,
    onDismissMessage: () -> Unit,
) {
    val profile = uiState.currentProfile
    var activeTab by remember { mutableStateOf(CreatorTab.OVERVIEW) }
    var showPayoutDialog by remember { mutableStateOf(false) }

    if (profile == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            EmptyStateView(
                title = "Sign in to access Creator Studio",
                description = "Manage products, analytics, coupons, and verified Paystack payouts from your Kora Studio.",
            )
        }
        return
    }

    if (profile.role == "customer") {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            EmptyStateView(
                title = "Creator Studio is Free",
                description = "Activate your free Creator account to launch your storefront and sell digital products. No payment, subscription, or bank card is required.",
                actionLabel = "Activate Creator Account — Free",
                onAction = onSwitchToCreator,
            )
        }
        return
    }

    val paidOrders = remember(uiState.creatorOrders) { uiState.creatorOrders.filter { it.status == "paid" } }
    val verifiedTxns = remember(uiState.creatorTransactions) { uiState.creatorTransactions.filter { it.status == "success" } }
    val totalRevenue = remember(verifiedTxns) { verifiedTxns.sumOf { it.amount } }
    val totalNet = remember(verifiedTxns) { verifiedTxns.sumOf { it.creatorNet } }
    val totalWithdrawn = remember(uiState.creatorPayouts) {
        uiState.creatorPayouts.filter { it.status != "rejected" }.sumOf { it.amount }
    }
    val availableBalance = maxOf(0.0, totalNet - totalWithdrawn)
    val uniqueCustomers = remember(paidOrders) { paidOrders.map { it.buyerEmail.lowercase() }.distinct().size }
    val primaryCurrency = uiState.creatorProducts.firstOrNull()?.currency ?: "NGN"

    val chartPoints = remember(verifiedTxns) {
        if (verifiedTxns.isEmpty()) emptyList()
        else verifiedTxns.take(6).reversed().mapIndexed { idx, txn ->
            "Sale ${idx + 1}" to txn.amount
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(KoraSurface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            KoraStatusBanner(
                message = uiState.errorBanner ?: uiState.successBanner,
                isError = uiState.errorBanner != null,
                onDismiss = onDismissMessage,
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Creator Studio", style = MaterialTheme.typography.headlineLarge, color = KoraInk)
                    Text(
                        text = "kora.app/store/${profile.username}",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoraPurplePrimary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onOpenStorefront(profile.username) },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Store")
                    }
                    Button(
                        onClick = onCreateProduct,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("studio_new_product_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                CreatorTab.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(idx, CreatorTab.entries.size),
                    ) {
                        Text(
                            when (tab) {
                                CreatorTab.OVERVIEW -> "Overview"
                                CreatorTab.PRODUCTS -> "Products"
                                CreatorTab.MARKETING -> "Marketing"
                                CreatorTab.SETTINGS -> "Settings"
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        when (activeTab) {
            CreatorTab.OVERVIEW -> {
                item {
                    val cols = if (isExpandedWidth) 3 else 2
                    val stats = listOf(
                        Triple("Total Revenue", AppConfig.formatCurrency(totalRevenue, primaryCurrency), "${paidOrders.size} verified sales"),
                        Triple("Available Balance", AppConfig.formatCurrency(availableBalance, primaryCurrency), "Net after fees & payouts"),
                        Triple("Customers", "$uniqueCustomers", "Unique verified buyers"),
                        Triple("Products", "${uiState.creatorProducts.size}", "${uiState.creatorProducts.count { it.status == "published" }} published"),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        stats.chunked(cols).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                row.forEachIndexed { i, (t, v, s) ->
                                    KoraStatCard(
                                        title = t,
                                        value = v,
                                        subtitle = s,
                                        icon = when (t) {
                                            "Total Revenue" -> Icons.Filled.Payments
                                            "Available Balance" -> Icons.Filled.AccountBalanceWallet
                                            "Customers" -> Icons.Filled.Group
                                            else -> Icons.Filled.Inventory2
                                        },
                                        accent = if (t == "Available Balance") KoraEmerald else KoraPurplePrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (row.size < cols) repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { showPayoutDialog = true },
                            enabled = availableBalance > 0.0,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Filled.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Request Payout")
                        }
                        OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Metrics")
                        }
                    }
                }

                item {
                    KoraRevenueChart(points = chartPoints)
                }

                item {
                    SectionHeader(title = "Recent Transactions", subtitle = "Verified payment ledger from Supabase")
                }

                if (uiState.creatorTransactions.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "No transactions yet",
                            description = "Share your storefront link to start receiving Paystack-verified NGN & global orders.",
                        )
                    }
                } else {
                    items(uiState.creatorTransactions.take(10), key = { it.id }) { txn ->
                        Surface(
                            color = KoraWhite,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, KoraOutline),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(txn.reference, style = MaterialTheme.typography.labelSmall, color = KoraPurplePrimary)
                                    Text(
                                        "Channel: ${txn.paymentMethod ?: txn.gateway} • Net ${AppConfig.formatCurrency(txn.creatorNet, txn.currency)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = KoraMutedInk,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(AppConfig.formatCurrency(txn.amount, txn.currency), style = MaterialTheme.typography.titleMedium, color = KoraInk)
                                    Text(
                                        txn.status.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (txn.status == "success") KoraEmerald else KoraAmber,
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiState.notifications.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Notifications (${uiState.notifications.count { !it.isRead }} unread)")
                    }
                    items(uiState.notifications.take(8), key = { it.id }) { notif ->
                        Surface(
                            onClick = { onMarkNotificationRead(notif.id) },
                            color = if (notif.isRead) KoraWhite else KoraPurpleSoft,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, KoraOutline),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                Text(notif.title, style = MaterialTheme.typography.titleMedium, color = KoraInk)
                                Text(notif.message, style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                            }
                        }
                    }
                }
            }

            CreatorTab.PRODUCTS -> {
                if (uiState.creatorProducts.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "Create your first digital product",
                            description = "Sell ebooks (PDF/EPUB), templates, audio packs, online courses, memberships, or event tickets.",
                            actionLabel = "Create Product",
                            onAction = onCreateProduct,
                        )
                    }
                } else {
                    items(uiState.creatorProducts, key = { it.id }) { product ->
                        Surface(
                            color = KoraWhite,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, KoraOutline),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(product.title, style = MaterialTheme.typography.titleMedium, color = KoraInk)
                                        Text(
                                            "${AppConfig.productTypeLabel(product.productType)} • ${AppConfig.formatCurrency(product.price, product.currency)} • ${product.salesCount} sales",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = KoraMutedInk,
                                        )
                                    }
                                    AssistChip(
                                        onClick = { onToggleProductStatus(product) },
                                        label = { Text(product.status.uppercase()) },
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onEditProduct(product) }, shape = RoundedCornerShape(10.dp)) {
                                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Edit")
                                    }
                                    if (product.productType == "course") {
                                        FilledTonalButton(onClick = { onOpenCourseBuilder(product) }, shape = RoundedCornerShape(10.dp)) {
                                            Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Curriculum")
                                        }
                                    }
                                    IconButton(onClick = { onDeleteProduct(product.id) }) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete product", tint = KoraRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CreatorTab.MARKETING -> {
                item {
                    MarketingToolsSection(
                        uiState = uiState,
                        primaryCurrency = primaryCurrency,
                        onCreateCoupon = onCreateCoupon,
                        onToggleCoupon = onToggleCoupon,
                        onSendCartReminder = onSendCartReminder,
                        onCreateCampaign = onCreateCampaign,
                    )
                }
            }

            CreatorTab.SETTINGS -> {
                item {
                    CreatorSettingsSection(
                        profile = profile,
                        isBusy = uiState.isBusy,
                        onSaveProfile = onSaveProfile,
                    )
                }
            }
        }
    }

    if (showPayoutDialog) {
        var payoutAmt by remember { mutableStateOf(availableBalance.toInt().toString()) }
        val defaultBank = listOfNotNull(profile.bankName, profile.accountNumber, profile.accountName).joinToString(" • ")
        var bankInfo by remember { mutableStateOf(defaultBank) }
        AlertDialog(
            onDismissRequest = { showPayoutDialog = false },
            title = { Text("Request Verified Payout") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Available: ${AppConfig.formatCurrency(availableBalance, primaryCurrency)}", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = payoutAmt,
                        onValueChange = { payoutAmt = it },
                        label = { Text("Amount ($primaryCurrency)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = bankInfo,
                        onValueChange = { bankInfo = it },
                        label = { Text("Bank & Account Details") },
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = payoutAmt.toDoubleOrNull() ?: 0.0
                        if (amt > 0.0 && amt <= availableBalance && bankInfo.isNotBlank()) {
                            onRequestPayout(amt, primaryCurrency, bankInfo)
                            showPayoutDialog = false
                        }
                    }
                ) { Text("Submit Request") }
            },
            dismissButton = {
                TextButton(onClick = { showPayoutDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun MarketingToolsSection(
    uiState: KoraUiState,
    primaryCurrency: String,
    onCreateCoupon: (code: String, type: String, value: Double, currency: String, maxUses: Int) -> Unit,
    onToggleCoupon: (id: String, active: Boolean) -> Unit,
    onSendCartReminder: (id: String) -> Unit,
    onCreateCampaign: (title: String, subject: String, body: String) -> Unit,
) {
    var couponCode by remember { mutableStateOf("") }
    var couponType by remember { mutableStateOf("percent") }
    var couponValue by remember { mutableStateOf("20") }
    var couponMaxUses by remember { mutableStateOf("100") }

    var campTitle by remember { mutableStateOf("") }
    var campSubject by remember { mutableStateOf("") }
    var campBody by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Coupons
        Surface(
            color = KoraWhite,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, KoraOutline),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Discount Coupons", style = MaterialTheme.typography.titleLarge, color = KoraInk)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = couponType == "percent", onClick = { couponType = "percent" }, label = { Text("% Percent") })
                    FilterChip(selected = couponType == "fixed", onClick = { couponType = "fixed" }, label = { Text("Fixed $primaryCurrency") })
                }
                OutlinedTextField(value = couponCode, onValueChange = { couponCode = it.uppercase() }, label = { Text("Coupon Code (e.g. LAUNCH20)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = couponValue, onValueChange = { couponValue = it }, label = { Text("Value") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = couponMaxUses, onValueChange = { couponMaxUses = it }, label = { Text("Max Uses") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Button(
                    onClick = {
                        val v = couponValue.toDoubleOrNull() ?: 0.0
                        val m = couponMaxUses.toIntOrNull() ?: 100
                        if (couponCode.trim().length >= 3 && v > 0) {
                            onCreateCoupon(couponCode, couponType, v, primaryCurrency, m)
                            couponCode = ""
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Create Coupon") }

                uiState.creatorCoupons.forEach { c ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(c.code, style = MaterialTheme.typography.labelLarge, color = KoraPurplePrimary)
                            Text("${c.discountValue} (${c.discountType}) • ${c.usedCount}/${c.maxUses} used", style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                        }
                        Switch(checked = c.isActive, onCheckedChange = { onToggleCoupon(c.id, it) })
                    }
                }
            }
        }

        // Abandoned Cart Reminders
        Surface(
            color = KoraWhite,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, KoraOutline),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Abandoned Cart Recovery (${uiState.creatorAbandonedCarts.size})", style = MaterialTheme.typography.titleLarge, color = KoraInk)
                if (uiState.creatorAbandonedCarts.isEmpty()) {
                    Text("No abandoned checkouts logged yet.", style = MaterialTheme.typography.bodyMedium, color = KoraSubtleInk)
                } else {
                    uiState.creatorAbandonedCarts.forEach { cart ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(cart.buyerEmail, style = MaterialTheme.typography.titleMedium)
                                Text(AppConfig.formatCurrency(cart.amount, cart.currency), style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                            }
                            if (cart.reminderSent) {
                                Text("Reminder Sent", style = MaterialTheme.typography.labelSmall, color = KoraEmerald)
                            } else {
                                FilledTonalButton(onClick = { onSendCartReminder(cart.id) }) {
                                    Text("Send Reminder")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Promotional Campaigns
        Surface(
            color = KoraWhite,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, KoraOutline),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Email & Promotional Campaigns", style = MaterialTheme.typography.titleLarge, color = KoraInk)
                OutlinedTextField(value = campTitle, onValueChange = { campTitle = it }, label = { Text("Campaign Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = campSubject, onValueChange = { campSubject = it }, label = { Text("Email Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = campBody, onValueChange = { campBody = it }, label = { Text("Message Body") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        if (campTitle.isNotBlank() && campSubject.isNotBlank() && campBody.isNotBlank()) {
                            onCreateCampaign(campTitle, campSubject, campBody)
                            campTitle = ""; campSubject = ""; campBody = ""
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Launch Campaign") }

                uiState.creatorCampaigns.forEach { camp ->
                    Text("• ${camp.title} — ${camp.subject} (${camp.status.uppercase()})", style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                }
            }
        }
    }
}

@Composable
private fun CreatorSettingsSection(
    profile: com.example.data.model.UserProfile,
    isBusy: Boolean,
    onSaveProfile: (fullName: String, storeName: String, storeDesc: String, bankName: String, acctNum: String, acctName: String, avatarUri: Uri?) -> Unit,
) {
    var fullName by remember(profile.id) { mutableStateOf(profile.fullName) }
    var storeName by remember(profile.id) { mutableStateOf(profile.storeName.orEmpty()) }
    var storeDesc by remember(profile.id) { mutableStateOf(profile.storeDescription.orEmpty()) }
    var bankName by remember(profile.id) { mutableStateOf(profile.bankName.orEmpty()) }
    var acctNum by remember(profile.id) { mutableStateOf(profile.accountNumber.orEmpty()) }
    var acctName by remember(profile.id) { mutableStateOf(profile.accountName.orEmpty()) }
    var selectedAvatarUri by remember { mutableStateOf<Uri?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectedAvatarUri = uri
    }

    Surface(
        color = KoraWhite,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, KoraOutline),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Storefront & Payout Settings", style = MaterialTheme.typography.titleLarge, color = KoraInk)
            OutlinedButton(
                onClick = { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (selectedAvatarUri != null) "Avatar Selected" else "Upload Store Avatar")
            }
            OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = storeName, onValueChange = { storeName = it }, label = { Text("Store Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = storeDesc, onValueChange = { storeDesc = it }, label = { Text("Store Description") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            HorizontalDivider(color = KoraOutline)
            Text("Payout Bank Account (NGN / Global)", style = MaterialTheme.typography.titleMedium, color = KoraInk)
            OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bank Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = acctNum, onValueChange = { acctNum = it }, label = { Text("Account Number / IBAN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = acctName, onValueChange = { acctName = it }, label = { Text("Account Holder Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Button(
                onClick = {
                    onSaveProfile(fullName, storeName, storeDesc, bankName, acctNum, acctName, selectedAvatarUri)
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Save Settings", fontWeight = FontWeight.Bold)
            }
        }
    }
}
