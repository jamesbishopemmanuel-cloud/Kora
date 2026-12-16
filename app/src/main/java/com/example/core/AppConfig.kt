package com.example.core

import com.example.BuildConfig
import java.text.NumberFormat
import java.util.Locale

object AppConfig {
    val koraApiUrl: String
        get() = BuildConfig.KORA_API_URL.trim().trimEnd('/')

    val isBackendConfigured: Boolean
        get() = koraApiUrl.startsWith("https://") && !koraApiUrl.contains("YOUR_")

    val appwriteEndpoint: String
        get() = BuildConfig.APPWRITE_ENDPOINT.trim().trimEnd('/')
    val appwriteProjectId: String
        get() = BuildConfig.APPWRITE_PROJECT_ID.trim()
    val appwriteRecoveryUrl: String
        get() = BuildConfig.APPWRITE_RECOVERY_URL.trim()
    val appwriteVerificationUrl: String
        get() = BuildConfig.APPWRITE_VERIFICATION_URL.trim()
    val isAppwriteConfigured: Boolean
        get() = appwriteEndpoint.startsWith("https://") && appwriteProjectId.isNotBlank() && !appwriteProjectId.startsWith("YOUR_")

    val flutterwavePublicKey: String
        get() = BuildConfig.FLUTTERWAVE_PUBLIC_KEY.trim()

    val isFlutterwaveConfigured: Boolean
        get() = flutterwavePublicKey.startsWith("FLWPUBK")

    val supportedCurrencies = listOf("NGN", "USD", "GBP", "GHS", "KES", "EUR")

    val productTypes = listOf(
        "ebook" to "Ebook (PDF / EPUB)",
        "digital_file" to "Digital File",
        "template" to "Template & Graphics",
        "audio" to "Audio Product",
        "course" to "Online Course",
        "subscription" to "Membership",
        "ticket" to "Event Ticket",
    )

    val categories = listOf(
        "All",
        "Business",
        "Design",
        "Tech & Code",
        "Finance",
        "Audio & Music",
        "Education",
        "Events",
        "Lifestyle",
    )

    fun formatCurrency(amount: Double, currency: String): String {
        val symbol = when (currency.uppercase(Locale.US)) {
            "NGN" -> "₦"
            "USD" -> "$"
            "GBP" -> "£"
            "EUR" -> "€"
            "GHS" -> "₵"
            "KES" -> "KSh "
            else -> "$currency "
        }
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
            maximumFractionDigits = 2
        }
        return "$symbol${nf.format(amount)}"
    }

    fun productTypeLabel(type: String): String =
        productTypes.firstOrNull { it.first == type }?.second ?: type.replaceFirstChar { it.uppercase() }
}
