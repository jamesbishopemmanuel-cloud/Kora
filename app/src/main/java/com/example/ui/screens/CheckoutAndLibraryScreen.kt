package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.example.data.model.OrderRecord
import com.example.data.model.Product
import com.example.ui.KoraUiState
import com.example.ui.PaymentFlowStage
import com.example.ui.components.EmptyStateView
import com.example.ui.components.KoraStatusBanner
import com.example.ui.theme.*

@Composable
fun CheckoutScreen(
    uiState: KoraUiState,
    onBack: () -> Unit,
    onUpdateFields: (name: String, email: String, phone: String, coupon: String, includeUpsell: Boolean) -> Unit,
    onApplyCoupon: () -> Unit,
    onPayWithPaystack: (launchUrl: (String) -> Unit) -> Unit,
    onVerifyPayment: () -> Unit,
    onAbandonCheckout: () -> Unit,
    onOpenAuth: () -> Unit,
    onOpenLibrary: () -> Unit,
    onDismissMessage: () -> Unit,
) {
    val checkout = uiState.checkout
    val product = checkout.product
    val context = LocalContext.current
    var localError by remember { mutableStateOf<String?>(null) }

    fun openSafeUrl(url: String) {
        if (url.startsWith("https://")) {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = {
                        onAbandonCheckout()
                        onBack()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Secure Checkout", style = MaterialTheme.typography.headlineMedium, color = KoraInk)
            }
        }

        item {
            KoraStatusBanner(
                message = localError ?: uiState.errorBanner,
                isError = true,
                onDismiss = { localError = null; onDismissMessage() },
            )
        }

        if (product == null) {
            item {
                EmptyStateView(
                    title = "No product selected",
                    description = "Choose a digital product from Explore to begin checkout.",
                    actionLabel = "Back to Explore",
                    onAction = onBack,
                )
            }
        } else {
            item {
                Surface(color = KoraWhite, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, KoraOutline)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Order Summary", style = MaterialTheme.typography.titleLarge, color = KoraInk)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(product.title, style = MaterialTheme.typography.bodyLarge, color = KoraInk, modifier = Modifier.weight(1f))
                            Text(AppConfig.formatCurrency(product.price, product.currency), style = MaterialTheme.typography.titleMedium, color = KoraInk)
                        }
                        if (checkout.upsellProduct != null && checkout.upsellProduct.currency == product.currency) {
                            Surface(color = KoraPurpleSoft, shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Recommended Add-on", style = MaterialTheme.typography.labelSmall, color = KoraPurplePrimary)
                                        Text(checkout.upsellProduct.title, style = MaterialTheme.typography.titleMedium)
                                        Text(AppConfig.formatCurrency(checkout.upsellProduct.price, product.currency), style = MaterialTheme.typography.bodyMedium, color = KoraPurplePrimary)
                                    }
                                    Checkbox(
                                        checked = checkout.includeUpsell,
                                        onCheckedChange = { checked ->
                                            onUpdateFields(checkout.buyerName, checkout.buyerEmail, checkout.buyerPhone, checkout.couponInput, checked)
                                        },
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = KoraOutline)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Subtotal", color = KoraMutedInk)
                            Text(AppConfig.formatCurrency(checkout.subtotal, product.currency), color = KoraInk)
                        }
                        if (checkout.discountAmount > 0.0) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Discount (${checkout.appliedCoupon?.code})", color = KoraEmerald)
                                Text("-${AppConfig.formatCurrency(checkout.discountAmount, product.currency)}", color = KoraEmerald)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Due", style = MaterialTheme.typography.titleLarge, color = KoraInk)
                            Text(
                                AppConfig.formatCurrency(checkout.totalAmount, product.currency),
                                style = MaterialTheme.typography.headlineMedium,
                                color = KoraPurplePrimary,
                            )
                        }
                    }
                }
            }

            if (checkout.stage == PaymentFlowStage.VERIFIED_PAID) {
                item {
                    Surface(
                        color = KoraEmeraldSoft,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, KoraEmerald.copy(alpha = 0.4f)),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Verified, contentDescription = null, tint = KoraEmerald)
                                Text("Payment Verified!", style = MaterialTheme.typography.titleLarge, color = KoraEmerald)
                            }
                            Text("Reference: ${checkout.reference}", style = MaterialTheme.typography.labelSmall, color = KoraInk)
                            Text("Your order is confirmed and digital access is unlocked.", style = MaterialTheme.typography.bodyMedium, color = KoraInk)
                            if (!checkout.downloadUrl.isNullOrBlank()) {
                                Button(
                                    onClick = { openSafeUrl(checkout.downloadUrl) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Download ${checkout.downloadFileName ?: "Digital Product"}")
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenLibrary,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Open My Library & Courses")
                            }
                        }
                    }
                }
            } else {
                item {
                    Surface(color = KoraWhite, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, KoraOutline)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Customer Details", style = MaterialTheme.typography.titleLarge, color = KoraInk)
                            if (!uiState.session.isLoggedIn) {
                                Surface(color = KoraPurpleSoft, shape = RoundedCornerShape(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("Sign in required for verified delivery", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        TextButton(onClick = onOpenAuth) { Text("Sign In") }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = checkout.buyerName,
                                onValueChange = { onUpdateFields(it, checkout.buyerEmail, checkout.buyerPhone, checkout.couponInput, checkout.includeUpsell) },
                                label = { Text("Full Name *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("checkout_name_input"),
                            )
                            OutlinedTextField(
                                value = checkout.buyerEmail,
                                onValueChange = { onUpdateFields(checkout.buyerName, it, checkout.buyerPhone, checkout.couponInput, checkout.includeUpsell) },
                                label = { Text("Email Address *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("checkout_email_input"),
                            )
                            OutlinedTextField(
                                value = checkout.buyerPhone,
                                onValueChange = { onUpdateFields(checkout.buyerName, checkout.buyerEmail, it, checkout.couponInput, checkout.includeUpsell) },
                                label = { Text("Phone Number (for Nigerian Bank/USSD)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = checkout.couponInput,
                                    onValueChange = { onUpdateFields(checkout.buyerName, checkout.buyerEmail, checkout.buyerPhone, it.uppercase(), checkout.includeUpsell) },
                                    label = { Text("Promo / Coupon Code") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                FilledTonalButton(onClick = onApplyCoupon, modifier = Modifier.height(52.dp)) {
                                    Text("Apply")
                                }
                            }

                            if (!checkout.statusMessage.isNullOrBlank()) {
                                Surface(
                                    color = if (checkout.stage == PaymentFlowStage.FAILED) KoraRedSoft else KoraPurpleSoft,
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(checkout.statusMessage, style = MaterialTheme.typography.bodyMedium, color = KoraInk)
                                        if (checkout.reference.isNotBlank()) {
                                            Text("Ref: ${checkout.reference}", style = MaterialTheme.typography.labelSmall, color = KoraPurplePrimary)
                                        }
                                    }
                                }
                            }

                            Text(
                                text = "Supported via Paystack: Cards, Bank Transfer, USSD, Mobile Money (${product.currency})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = KoraSubtleInk,
                            )

                            Button(
                                onClick = {
                                    localError = null
                                    if (checkout.buyerName.trim().length < 2) {
                                        localError = "Enter your full name."
                                        return@Button
                                    }
                                    if (!checkout.buyerEmail.contains("@")) {
                                        localError = "Enter a valid email address."
                                        return@Button
                                    }
                                    onPayWithPaystack(::openSafeUrl)
                                },
                                enabled = checkout.stage != PaymentFlowStage.INITIALIZING && checkout.stage != PaymentFlowStage.VERIFYING,
                                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("pay_now_button"),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                if (checkout.stage == PaymentFlowStage.INITIALIZING) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = KoraWhite, strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text("Pay with Paystack • ${AppConfig.formatCurrency(checkout.totalAmount, product.currency)}", fontWeight = FontWeight.Bold)
                            }

                            if (checkout.stage == PaymentFlowStage.AWAITING_GATEWAY || checkout.stage == PaymentFlowStage.VERIFYING) {
                                OutlinedButton(
                                    onClick = onVerifyPayment,
                                    enabled = checkout.stage != PaymentFlowStage.VERIFYING,
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("verify_payment_button"),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    if (checkout.stage == PaymentFlowStage.VERIFYING) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text("I've Completed Payment — Verify Now")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

enum class LibraryTab { PURCHASES, COURSES, MEMBERSHIPS }

@Composable
fun LibraryAndLearningScreen(
    uiState: KoraUiState,
    onOpenAuth: () -> Unit,
    onOpenCourse: (Product) -> Unit,
    onToggleLesson: (lessonId: String, completed: Boolean, courseProductId: String) -> Unit,
    onDownloadAsset: (productId: String, onUrlReady: (String) -> Unit) -> Unit,
    onCancelSubscription: (String) -> Unit,
    onRequestRefund: (orderId: String, reason: String) -> Unit,
    onDismissMessage: () -> Unit,
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(LibraryTab.PURCHASES) }
    var activeCourse by remember { mutableStateOf<Product?>(null) }
    var refundOrderTarget by remember { mutableStateOf<OrderRecord?>(null) }

    if (uiState.currentProfile == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            EmptyStateView(
                title = "Your Digital Library",
                description = "Sign in to access purchased ebooks, downloads, enrolled video courses, certificates, and memberships.",
                actionLabel = "Sign In",
                onAction = onOpenAuth,
            )
        }
        return
    }

    if (activeCourse != null) {
        val course = activeCourse!!
        val enrollment = uiState.enrollments.firstOrNull { it.productId == course.id }
        val completedIds = uiState.lessonProgress.filter { it.completed }.map { it.lessonId }.toSet()
        val allLessons = uiState.selectedCourseLessons.values.flatten()
        val progressPct = if (allLessons.isEmpty()) 0f else allLessons.count { it.id in completedIds }.toFloat() / allLessons.size

        LazyColumn(
            modifier = Modifier.fillMaxSize().background(KoraSurface),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = { activeCourse = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to library")
                    }
                    Column {
                        Text(course.title, style = MaterialTheme.typography.titleLarge, color = KoraInk)
                        Text("${(progressPct * 100).toInt()}% completed", style = MaterialTheme.typography.labelMedium, color = KoraPurplePrimary)
                    }
                }
                LinearProgressIndicator(
                    progress = { progressPct },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    color = KoraPurplePrimary,
                )
            }

            if (enrollment?.certificateCode != null) {
                item {
                    Surface(
                        color = KoraEmeraldSoft,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, KoraEmerald),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = KoraEmerald)
                                Text("Certificate of Completion", style = MaterialTheme.typography.titleLarge, color = KoraInk)
                            }
                            Text("Awarded to ${uiState.currentProfile.fullName}", style = MaterialTheme.typography.bodyLarge)
                            Text("Course: ${course.title}", style = MaterialTheme.typography.bodyMedium)
                            Text("Certificate ID: ${enrollment.certificateCode}", style = MaterialTheme.typography.labelSmall, color = KoraEmerald)
                        }
                    }
                }
            }

            uiState.selectedCourseModules.forEach { mod ->
                item {
                    Text(mod.title, style = MaterialTheme.typography.titleMedium, color = KoraPurplePrimary)
                }
                val lessons = uiState.selectedCourseLessons[mod.id].orEmpty()
                items(lessons, key = { it.id }) { lesson ->
                    val isDone = lesson.id in completedIds
                    Surface(
                        color = KoraWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, KoraOutline),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(lesson.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Checkbox(
                                    checked = isDone,
                                    onCheckedChange = { onToggleLesson(lesson.id, it, course.id) },
                                )
                            }
                            if (!lesson.contentText.isNullOrBlank()) {
                                Text(lesson.contentText, style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                            }
                            if (!lesson.videoUrl.isNullOrBlank() && lesson.videoUrl.startsWith("https://")) {
                                FilledTonalButton(
                                    onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lesson.videoUrl))) },
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Watch Video Lesson (${lesson.durationMinutes}m)")
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    val productMap = remember(uiState.marketplaceProducts) { uiState.marketplaceProducts.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(KoraSurface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            KoraStatusBanner(
                message = uiState.errorBanner ?: uiState.successBanner,
                isError = uiState.errorBanner != null,
                onDismiss = onDismissMessage,
            )
            Text("My Library & Learning", style = MaterialTheme.typography.headlineLarge, color = KoraInk)
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                LibraryTab.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(idx, LibraryTab.entries.size),
                    ) {
                        Text(
                            when (tab) {
                                LibraryTab.PURCHASES -> "Purchases"
                                LibraryTab.COURSES -> "Courses"
                                LibraryTab.MEMBERSHIPS -> "Memberships"
                            }
                        )
                    }
                }
            }
        }

        when (activeTab) {
            LibraryTab.PURCHASES -> {
                val paidOrders = uiState.buyerOrders.filter { it.status == "paid" }
                if (paidOrders.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "No verified purchases yet",
                            description = "Digital ebooks, templates, audio files, and tickets you purchase will unlock here.",
                        )
                    }
                } else {
                    items(paidOrders, key = { it.id }) { order ->
                        val prod = productMap[order.productId]
                        Surface(color = KoraWhite, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, KoraOutline)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(prod?.title ?: "Digital Order", style = MaterialTheme.typography.titleMedium, color = KoraInk)
                                Text("Ref: ${order.reference} • ${AppConfig.formatCurrency(order.totalAmount, order.currency)}", style = MaterialTheme.typography.labelSmall, color = KoraPurplePrimary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (prod?.assetPath != null) {
                                        Button(
                                            onClick = {
                                                onDownloadAsset(order.productId) { url ->
                                                    if (url.startsWith("https://")) {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Download")
                                        }
                                    }
                                    OutlinedButton(onClick = { refundOrderTarget = order }, shape = RoundedCornerShape(10.dp)) {
                                        Text("Request Refund")
                                    }
                                }
                            }
                        }
                    }
                }
            }
            LibraryTab.COURSES -> {
                if (uiState.enrollments.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "No enrolled courses yet",
                            description = "Enroll in any online course from Explore to track lessons and earn completion certificates.",
                        )
                    }
                } else {
                    items(uiState.enrollments, key = { it.id }) { enrollment ->
                        val course = productMap[enrollment.productId]
                        Surface(color = KoraWhite, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, KoraOutline)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(course?.title ?: "Course", style = MaterialTheme.typography.titleMedium, color = KoraInk)
                                if (enrollment.certificateCode != null) {
                                    Text("Completed • Cert ${enrollment.certificateCode}", style = MaterialTheme.typography.labelSmall, color = KoraEmerald)
                                }
                                Button(
                                    onClick = {
                                        if (course != null) {
                                            onOpenCourse(course)
                                            activeCourse = course
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("Open Course Player")
                                }
                            }
                        }
                    }
                }
            }
            LibraryTab.MEMBERSHIPS -> {
                if (uiState.subscriptions.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "No active memberships",
                            description = "Subscribe to creator memberships for recurring premium resources.",
                        )
                    }
                } else {
                    items(uiState.subscriptions, key = { it.id }) { sub ->
                        val prod = productMap[sub.productId]
                        Surface(color = KoraWhite, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, KoraOutline)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(prod?.title ?: "Membership", style = MaterialTheme.typography.titleMedium)
                                    Text("${AppConfig.formatCurrency(sub.amount, sub.currency)} • ${sub.status.uppercase()}", style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
                                }
                                if (sub.status == "active") {
                                    OutlinedButton(onClick = { onCancelSubscription(sub.id) }) { Text("Cancel") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (refundOrderTarget != null) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { refundOrderTarget = null },
            title = { Text("Request Refund") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason for refund request") },
                    minLines = 3,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reason.trim().length >= 5) {
                            onRequestRefund(refundOrderTarget!!.id, reason)
                            refundOrderTarget = null
                        }
                    }
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { refundOrderTarget = null }) { Text("Cancel") }
            },
        )
    }
}
