package com.example.core

import com.example.BuildConfig
import java.text.NumberFormat
import java.util.Locale

object AppConfig {
    // Public GitHub Pages site used for shareable product, affiliate, and storefront URLs.
    const val publicSiteBaseUrl = "https://jamesbishopemmanuel-cloud.github.io/Kora"

    // Kora's Express API is separate from Supabase. Never fall back to the Supabase URL:
    // payment routes such as /functions/v1/init-payment exist on the Kora backend only.
    // Railway-hosted Kavora API. A GitHub Actions KORA_API_URL value may override this default.
    private const val defaultKoraApiUrl = "https://kora-production-aaf1e986.up.railway.app"

    val koraApiUrl: String
        get() = BuildConfig.KORA_API_URL.trim().trimEnd('/').ifBlank { defaultKoraApiUrl }

    val isBackendConfigured: Boolean
        get() = koraApiUrl.startsWith("https://") &&
            !koraApiUrl.contains("YOUR_") &&
            !koraApiUrl.equals(supabaseUrl, ignoreCase = true) &&
            isSupabaseConfigured

    val supabaseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
    val supabasePublishableKey: String
        get() = BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim()
    val supabaseAnonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    // Prefer the current publishable key; accept the legacy anon key as a fallback.
    val supabaseApiKey: String
        get() = supabasePublishableKey.ifBlank { supabaseAnonKey }
    val supabaseRedirectUrl: String
        get() = BuildConfig.SUPABASE_REDIRECT_URL.trim()
    val isSupabaseConfigured: Boolean
        get() = supabaseUrl.startsWith("https://") &&
            supabaseApiKey.isNotBlank() &&
            !supabaseUrl.contains("YOUR_") &&
            !supabaseApiKey.contains("YOUR_")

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
