package com.example.core

import com.example.BuildConfig
import java.text.NumberFormat
import java.util.Locale

object AppConfig {
    val supabaseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    val supabaseAnonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val flutterwavePublicKey: String
        get() = BuildConfig.FLUTTERWAVE_PUBLIC_KEY.trim()

    val googleWebClientId: String
        get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()

    val isSupabaseConfigured: Boolean
        get() = supabaseUrl.startsWith("https://") &&
            !supabaseUrl.contains("YOUR_SUPABASE") &&
            supabaseAnonKey.isNotBlank() &&
            !supabaseAnonKey.startsWith("YOUR_")

    val isFlutterwaveConfigured: Boolean
        get() = flutterwavePublicKey.startsWith("FLWPUBK")

    val isGoogleSignInConfigured: Boolean
        get() = googleWebClientId.isNotBlank() && !googleWebClientId.startsWith("YOUR_")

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
