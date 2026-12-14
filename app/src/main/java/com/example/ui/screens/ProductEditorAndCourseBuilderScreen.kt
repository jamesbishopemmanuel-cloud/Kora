package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.AppConfig
import com.example.data.model.Product
import com.example.ui.KoraUiState
import com.example.ui.components.KoraStatusBanner
import com.example.ui.theme.*

@Composable
fun ProductEditorScreen(
    uiState: KoraUiState,
    editingProduct: Product?,
    onBack: () -> Unit,
    onSave: (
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
    ) -> Unit,
    onDismissMessage: () -> Unit,
) {
    val context = LocalContext.current
    var title by remember(editingProduct?.id) { mutableStateOf(editingProduct?.title.orEmpty()) }
    var heroTagline by remember(editingProduct?.id) { mutableStateOf(editingProduct?.heroTagline.orEmpty()) }
    var description by remember(editingProduct?.id) { mutableStateOf(editingProduct?.description.orEmpty()) }
    var productType by remember(editingProduct?.id) { mutableStateOf(editingProduct?.productType ?: "ebook") }
    var category by remember(editingProduct?.id) { mutableStateOf(editingProduct?.category ?: "Business") }
    var currency by remember(editingProduct?.id) { mutableStateOf(editingProduct?.currency ?: "NGN") }
    var priceText by remember(editingProduct?.id) { mutableStateOf(editingProduct?.price?.toString() ?: "") }
    var comparePriceText by remember(editingProduct?.id) { mutableStateOf(editingProduct?.compareAtPrice?.toString().orEmpty()) }
    var affiliateEnabled by remember(editingProduct?.id) { mutableStateOf(editingProduct?.affiliateEnabled ?: true) }
    var commissionPctText by remember(editingProduct?.id) { mutableStateOf(editingProduct?.affiliateCommissionPct?.toInt()?.toString() ?: "15") }
    var billingInterval by remember(editingProduct?.id) { mutableStateOf(editingProduct?.billingInterval ?: "monthly") }
    var eventDate by remember(editingProduct?.id) { mutableStateOf(editingProduct?.eventDate.orEmpty()) }
    var eventVenue by remember(editingProduct?.id) { mutableStateOf(editingProduct?.eventVenue.orEmpty()) }
    var upsellProductId by remember(editingProduct?.id) { mutableStateOf(editingProduct?.upsellProductId) }
    var publishImmediately by remember(editingProduct?.id) { mutableStateOf((editingProduct?.status ?: "published") == "published") }

    var coverUri by remember { mutableStateOf<Uri?>(null) }
    var assetUri by remember { mutableStateOf<Uri?>(null) }
    var assetFileName by remember { mutableStateOf(editingProduct?.assetFileName) }
    var assetMimeType by remember { mutableStateOf("application/octet-stream") }
    var localError by remember { mutableStateOf<String?>(null) }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) coverUri = uri
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            assetUri = uri
            assetMimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    assetFileName = cursor.getString(idx)
                }
            }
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
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = if (editingProduct == null) "Create Digital Product" else "Edit Product",
                    style = MaterialTheme.typography.headlineMedium,
                    color = KoraInk,
                )
            }
        }

        item {
            KoraStatusBanner(
                message = localError ?: uiState.errorBanner,
                isError = true,
                onDismiss = { localError = null; onDismissMessage() },
            )
        }

        item {
            Surface(
                color = KoraWhite,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, KoraOutline),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Product Type", style = MaterialTheme.typography.titleMedium, color = KoraInk)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppConfig.productTypes.forEach { (key, label) ->
                            FilterChip(
                                selected = productType == key,
                                onClick = { productType = key },
                                label = { Text(label) },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Product Title *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("product_title_input"),
                    )

                    OutlinedTextField(
                        value = heroTagline,
                        onValueChange = { heroTagline = it },
                        label = { Text("Landing Page Tagline") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description *") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("product_description_input"),
                    )

                    Text("Category", style = MaterialTheme.typography.titleMedium, color = KoraInk)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppConfig.categories.filter { it != "All" }.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) },
                            )
                        }
                    }

                    Text("Currency & Pricing", style = MaterialTheme.typography.titleMedium, color = KoraInk)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppConfig.supportedCurrencies.forEach { curr ->
                            FilterChip(
                                selected = currency == curr,
                                onClick = { currency = curr },
                                label = { Text(curr) },
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it },
                            label = { Text("Price ($currency) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("product_price_input"),
                        )
                        OutlinedTextField(
                            value = comparePriceText,
                            onValueChange = { comparePriceText = it },
                            label = { Text("Compare Price") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (productType == "subscription") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = billingInterval == "monthly", onClick = { billingInterval = "monthly" }, label = { Text("Monthly") })
                            FilterChip(selected = billingInterval == "yearly", onClick = { billingInterval = "yearly" }, label = { Text("Yearly") })
                        }
                    }

                    if (productType == "ticket") {
                        OutlinedTextField(value = eventDate, onValueChange = { eventDate = it }, label = { Text("Event Date & Time") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = eventVenue, onValueChange = { eventVenue = it }, label = { Text("Event Venue / Stream Link") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }

                    HorizontalDivider(color = KoraOutline)
                    Text("Cover & Private Digital File", style = MaterialTheme.typography.titleMedium, color = KoraInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (coverUri != null) "Cover Ready" else "Cover Image")
                        }
                        OutlinedButton(
                            onClick = {
                                filePicker.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/epub+zip",
                                        "application/zip",
                                        "audio/*",
                                        "image/*",
                                        "*/*",
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(assetFileName?.take(14) ?: "Digital File")
                        }
                    }

                    HorizontalDivider(color = KoraOutline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Enable Affiliate Commissions", style = MaterialTheme.typography.titleMedium)
                        Switch(checked = affiliateEnabled, onCheckedChange = { affiliateEnabled = it })
                    }
                    if (affiliateEnabled) {
                        OutlinedTextField(
                            value = commissionPctText,
                            onValueChange = { commissionPctText = it },
                            label = { Text("Affiliate Commission % (e.g. 15)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // Cross-sell / Upsell link
                    val otherProducts = uiState.creatorProducts.filter { it.id != editingProduct?.id }
                    if (otherProducts.isNotEmpty()) {
                        Text("Checkout Upsell Product (Optional)", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = upsellProductId == null,
                                onClick = { upsellProductId = null },
                                label = { Text("None") },
                            )
                            otherProducts.forEach { other ->
                                FilterChip(
                                    selected = upsellProductId == other.id,
                                    onClick = { upsellProductId = other.id },
                                    label = { Text(other.title.take(18)) },
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Publish Immediately", style = MaterialTheme.typography.titleMedium)
                        Switch(checked = publishImmediately, onCheckedChange = { publishImmediately = it })
                    }

                    Button(
                        onClick = {
                            localError = null
                            val price = priceText.toDoubleOrNull()
                            if (title.trim().length < 3) {
                                localError = "Enter a product title (at least 3 characters)."
                                return@Button
                            }
                            if (description.trim().length < 10) {
                                localError = "Enter a clear product description."
                                return@Button
                            }
                            if (price == null || price < 0.0) {
                                localError = "Enter a valid numeric price."
                                return@Button
                            }
                            val pct = (commissionPctText.toDoubleOrNull() ?: 15.0).coerceIn(0.0, 80.0)
                            onSave(
                                editingProduct?.id,
                                title,
                                description,
                                heroTagline,
                                productType,
                                category,
                                price,
                                comparePriceText.toDoubleOrNull(),
                                currency,
                                affiliateEnabled,
                                pct,
                                billingInterval,
                                eventDate,
                                eventVenue,
                                upsellProductId,
                                if (publishImmediately) "published" else "draft",
                                coverUri,
                                "image/jpeg",
                                assetUri,
                                assetFileName,
                                assetMimeType,
                            )
                        },
                        enabled = !uiState.isBusy,
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_product_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        if (uiState.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = KoraWhite, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (editingProduct == null) "Publish Product" else "Save Changes", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun CourseBuilderScreen(
    uiState: KoraUiState,
    product: Product,
    onBack: () -> Unit,
    onAddModule: (productId: String, title: String) -> Unit,
    onAddLesson: (productId: String, moduleId: String, title: String, videoUrl: String, contentText: String, durationMinutes: Int, isFreePreview: Boolean) -> Unit,
) {
    var moduleTitle by remember { mutableStateOf("") }
    var selectedModuleId by remember(uiState.selectedCourseModules) {
        mutableStateOf(uiState.selectedCourseModules.firstOrNull()?.id)
    }
    var lessonTitle by remember { mutableStateOf("") }
    var videoUrl by remember { mutableStateOf("") }
    var contentText by remember { mutableStateOf("") }
    var durationText by remember { mutableStateOf("12") }
    var freePreview by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(KoraSurface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text("Course Curriculum Builder", style = MaterialTheme.typography.headlineMedium, color = KoraInk)
                    Text(product.title, style = MaterialTheme.typography.bodyMedium, color = KoraPurplePrimary)
                }
            }
        }

        item {
            Surface(color = KoraWhite, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, KoraOutline)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("1. Add Module", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = moduleTitle,
                        onValueChange = { moduleTitle = it },
                        label = { Text("Module Title (e.g. Module 1: Foundations)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            if (moduleTitle.trim().isNotBlank()) {
                                onAddModule(product.id, moduleTitle)
                                moduleTitle = ""
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Add Module") }
                }
            }
        }

        if (uiState.selectedCourseModules.isNotEmpty()) {
            item {
                Surface(color = KoraWhite, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, KoraOutline)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("2. Add Video / Text Lesson", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            uiState.selectedCourseModules.forEach { mod ->
                                FilterChip(
                                    selected = selectedModuleId == mod.id,
                                    onClick = { selectedModuleId = mod.id },
                                    label = { Text(mod.title) },
                                )
                            }
                        }
                        OutlinedTextField(value = lessonTitle, onValueChange = { lessonTitle = it }, label = { Text("Lesson Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = videoUrl, onValueChange = { videoUrl = it }, label = { Text("Video URL (MP4 / Stream URL)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = contentText, onValueChange = { contentText = it }, label = { Text("Lesson Notes / Summary") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = durationText,
                            onValueChange = { durationText = it },
                            label = { Text("Duration (minutes)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Free Preview Lesson")
                            Switch(checked = freePreview, onCheckedChange = { freePreview = it })
                        }
                        Button(
                            onClick = {
                                val modId = selectedModuleId ?: return@Button
                                if (lessonTitle.trim().isNotBlank()) {
                                    onAddLesson(product.id, modId, lessonTitle, videoUrl, contentText, durationText.toIntOrNull() ?: 10, freePreview)
                                    lessonTitle = ""; videoUrl = ""; contentText = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("Add Lesson") }
                    }
                }
            }

            item {
                Text("Current Curriculum", style = MaterialTheme.typography.titleLarge, color = KoraInk)
            }

            uiState.selectedCourseModules.forEach { mod ->
                item {
                    val lessons = uiState.selectedCourseLessons[mod.id].orEmpty()
                    Surface(color = KoraWhite, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, KoraOutline)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(mod.title, style = MaterialTheme.typography.titleMedium, color = KoraPurplePrimary)
                            if (lessons.isEmpty()) {
                                Text("No lessons yet", style = MaterialTheme.typography.bodyMedium, color = KoraSubtleInk)
                            } else {
                                lessons.forEach { l ->
                                    Text("• ${l.title} (${l.durationMinutes}m)", style = MaterialTheme.typography.bodyMedium, color = KoraInk)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
